#!/usr/bin/env python3
"""TP-REL-02: check that native libraries support 16 KB memory pages.

The rules come from the Android page-size guide
(https://developer.android.com/guide/practices/page-sizes):

* every ELF LOAD segment of a 64-bit library is aligned to at least 2**14 bytes;
* a PT_GNU_RELRO segment, if present, ends on a 16 KB boundary or exactly where the
  LOAD segment that contains it ends;
* in an APK, a library that is stored uncompressed (the default when AGP does not use
  legacy packaging) starts at a 16 KB-aligned offset in the zip file, so the platform can
  map it directly from the APK.

Only the 64-bit ABIs (arm64-v8a, x86_64) must comply. 32-bit libraries are reported for
information. The workflow also runs `zipalign -c -P 16 -v 4` on the same APKs.

Usage:
  check_16kb_alignment.py APK [APK ...]
  check_16kb_alignment.py --elf FILE [FILE ...]   ELF rules only (for example, libraries from an AAR)
  --report-only                                   print the table but never fail
"""

from __future__ import annotations

import argparse
import re
import struct
import sys
import zipfile
from dataclasses import dataclass

PAGE_16K = 0x4000
PT_LOAD = 1
PT_GNU_RELRO = 0x6474E552
REQUIRED_ABIS = {"arm64-v8a", "x86_64"}
LIB_ENTRY = re.compile(r"^lib/([^/]+)/([^/]+\.so)$")
MACHINES = {3: "x86", 40: "arm", 62: "x86_64", 183: "aarch64"}


@dataclass
class ElfFacts:
    bits: int
    machine: str
    min_load_align: int
    relro_ok: bool
    relro_note: str


def parse_elf(data: bytes) -> ElfFacts:
    if data[:4] != b"\x7fELF":
        raise ValueError("not an ELF file")
    ei_class, ei_data = data[4], data[5]
    endian = "<" if ei_data == 1 else ">"
    machine_id = struct.unpack_from(endian + "H", data, 0x12)[0]
    segments = []  # (type, vaddr, memsz, align)
    if ei_class == 2:
        phoff = struct.unpack_from(endian + "Q", data, 0x20)[0]
        phentsize, phnum = struct.unpack_from(endian + "HH", data, 0x36)
        for i in range(phnum):
            p_type, _flags, _off, vaddr, _paddr, _filesz, memsz, align = struct.unpack_from(
                endian + "IIQQQQQQ", data, phoff + i * phentsize)
            segments.append((p_type, vaddr, memsz, align))
        bits = 64
    elif ei_class == 1:
        phoff = struct.unpack_from(endian + "I", data, 0x1C)[0]
        phentsize, phnum = struct.unpack_from(endian + "HH", data, 0x2A)
        for i in range(phnum):
            p_type, _off, vaddr, _paddr, _filesz, memsz, _flags, align = struct.unpack_from(
                endian + "IIIIIIII", data, phoff + i * phentsize)
            segments.append((p_type, vaddr, memsz, align))
        bits = 32
    else:
        raise ValueError(f"unknown ELF class {ei_class}")

    loads = [s for s in segments if s[0] == PT_LOAD]
    if not loads:
        raise ValueError("no LOAD segments")
    min_align = min(s[3] for s in loads)

    relros = [s for s in segments if s[0] == PT_GNU_RELRO]
    if not relros:
        return ElfFacts(bits, MACHINES.get(machine_id, str(machine_id)), min_align, True, "no RELRO")
    relro_ok = True
    notes = []
    for _t, vaddr, memsz, _a in relros:
        end = vaddr + memsz
        if end % PAGE_16K == 0:
            notes.append("RELRO end 16 KB-aligned")
            continue
        containing = [l for l in loads if l[1] <= vaddr < l[1] + l[2]]
        if any(l[1] + l[2] == end for l in containing):
            notes.append("RELRO ends with its LOAD")
            continue
        relro_ok = False
        notes.append(f"RELRO end 0x{end:x} neither 16 KB-aligned nor at its LOAD end")
    return ElfFacts(bits, MACHINES.get(machine_id, str(machine_id)), min_align, relro_ok, "; ".join(notes))


def align_text(value: int) -> str:
    if value > 0 and value & (value - 1) == 0:
        return f"2**{value.bit_length() - 1}"
    return hex(value)


def local_data_offset(handle, info: zipfile.ZipInfo) -> int:
    handle.seek(info.header_offset)
    header = handle.read(30)
    if header[:4] != b"PK\x03\x04":
        raise ValueError(f"bad local header for {info.filename}")
    name_len, extra_len = struct.unpack_from("<HH", header, 26)
    return info.header_offset + 30 + name_len + extra_len


def check_apk(path: str) -> tuple[list[list[str]], list[str]]:
    rows, failures = [], []
    with zipfile.ZipFile(path) as archive, open(path, "rb") as handle:
        for info in archive.infolist():
            match = LIB_ENTRY.match(info.filename)
            if not match:
                continue
            abi, name = match.groups()
            required = abi in REQUIRED_ABIS
            problems = []
            if info.compress_type == zipfile.ZIP_STORED:
                offset = local_data_offset(handle, info)
                zip_state = "stored, offset aligned" if offset % PAGE_16K == 0 else f"stored, offset 0x{offset:x} NOT aligned"
                if offset % PAGE_16K:
                    problems.append("zip offset not 16 KB-aligned")
            else:
                zip_state = "compressed (extracted at install)"
            try:
                facts = parse_elf(archive.read(info.filename))
                load_state = align_text(facts.min_load_align)
                if facts.min_load_align < PAGE_16K:
                    problems.append(f"LOAD alignment {load_state} < 2**14")
                if not facts.relro_ok:
                    problems.append(facts.relro_note)
                relro_state = facts.relro_note
            except ValueError as error:
                load_state, relro_state = "?", str(error)
                problems.append(str(error))
            verdict = "ALIGNED" if not problems else ("UNALIGNED" if required else "unaligned (32-bit, informational)")
            rows.append([abi, name, str(info.file_size), zip_state, load_state, relro_state, verdict])
            if problems and required:
                failures.append(f"{path}: lib/{abi}/{name}: " + "; ".join(problems))
    return rows, failures


def check_elf_files(paths: list[str]) -> tuple[list[list[str]], list[str]]:
    rows, failures = [], []
    for path in paths:
        with open(path, "rb") as handle:
            data = handle.read()
        try:
            facts = parse_elf(data)
        except ValueError as error:
            rows.append([path, "?", "?", str(error), "ERROR"])
            failures.append(f"{path}: {error}")
            continue
        problems = []
        if facts.bits == 64 and facts.min_load_align < PAGE_16K:
            problems.append(f"LOAD alignment {align_text(facts.min_load_align)} < 2**14")
        if facts.bits == 64 and not facts.relro_ok:
            problems.append(facts.relro_note)
        verdict = "ALIGNED" if facts.min_load_align >= PAGE_16K and facts.relro_ok else (
            "UNALIGNED" if facts.bits == 64 else "unaligned (32-bit, informational)")
        rows.append([path, f"{facts.bits}-bit {facts.machine}", align_text(facts.min_load_align), facts.relro_note, verdict])
        if problems:
            failures.append(f"{path}: " + "; ".join(problems))
    return rows, failures


def print_table(header: list[str], rows: list[list[str]]) -> None:
    widths = [max(len(header[i]), *(len(r[i]) for r in rows)) if rows else len(header[i]) for i in range(len(header))]
    print("  ".join(h.ljust(w) for h, w in zip(header, widths)))
    for row in rows:
        print("  ".join(c.ljust(w) for c, w in zip(row, widths)))


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("paths", nargs="+")
    parser.add_argument("--elf", action="store_true", help="treat the paths as ELF files")
    parser.add_argument("--report-only", action="store_true", help="never fail")
    args = parser.parse_args()

    failures: list[str] = []
    if args.elf:
        rows, failures = check_elf_files(args.paths)
        print_table(["file", "class", "min LOAD align", "RELRO", "verdict"], rows)
    else:
        for apk in args.paths:
            rows, apk_failures = check_apk(apk)
            print(f"\n{apk}: {len(rows)} native libraries")
            if rows:
                print_table(["abi", "library", "bytes", "zip", "min LOAD align", "RELRO", "verdict"], rows)
            failures += apk_failures

    for failure in failures:
        level = "warning" if args.report_only else "error"
        print(f"::{level} title=TP-REL-02 16 KB alignment::{failure}")
    if failures and not args.report_only:
        print(f"TP-REL-02: {len(failures)} 64-bit native libraries are not 16 KB-compatible.")
        return 1
    print("TP-REL-02: every 64-bit native library checked is 16 KB-compatible." if not failures
          else f"TP-REL-02 (report only): {len(failures)} findings.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
