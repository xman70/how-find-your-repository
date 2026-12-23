#!/usr/bin/env python3
"""TEST_PLAN TP-PRIV-02, native part: can anything in the app but WebView use the network?

The dependency audit reads the names of the libraries, and the manifest audit their permissions.
Neither sees what compiled code does. MediaPipe's native library, for example, has a usage logger
of Google's inside (ADR-020), and since Phase 5 the app has the INTERNET permission for its browser.
This script reads the native libraries and the compiled Java and Kotlin code (DEX) of a built App
Bundle or APK. Each finding needs a written reason in config/native-audit.json, or the audit fails:

  networkImports   functions of Android's C library that open a connection, send, receive or look
                   up a host name, imported by a native library;
  networkNames     the same names as whole texts, which a library could look up at run time (dlsym);
  javaClasses      Java's network classes, named by a native library, which could call them;
  addresses        web addresses in a native library, without the parts that Android does not load,
                   such as the note of the compiler, which names the compiler's web address;
  dexClasses       Java's network classes, named in the app's compiled code.

It always fails when the compiled code holds a class of a network library itself, when a native
library needs a library outside Android's NDK, or when an arm64 library passes a network system
call's number to the kernel itself (the function `syscall` or an `svc` instruction). System calls
whose number it cannot read are counted. The other processor types are built from the same sources;
their system calls are not read. R8 may rename a class, which hides it from this audit; the
dependency audit rejects the libraries themselves.

While a section is missing from the configuration, its findings are warnings: nobody has reviewed
them yet. What the code really does is measured by the packet counter of scripts/release_check.py
(TP-PRIV-04); this audit shows what it could do.

Usage:
  python3 -I scripts/audit_native.py --config config/native-audit.json app-release.aab [more.apk ...]
"""

import argparse
import array
import collections
import json
import pathlib
import re
import struct
import sys
import zipfile

LIBRARY = re.compile(r"(?:^|/)(?:lib|jni)/([^/]+)/([^/]+\.so)$")
NETWORK = {
    "socket", "connect", "bind", "listen", "accept", "accept4", "send", "sendto", "sendmsg", "sendmmsg", "recv", "recvfrom", "recvmsg",
    "recvmmsg", "getaddrinfo", "gethostbyname", "gethostbyname2", "gethostbyname_r", "gethostbyname2_r", "res_query", "res_search",
    "res_send", "res_nquery", "res_nsend", "android_getaddrinfofornetwork", "android_setsocknetwork", "android_setprocnetwork",
    "android_res_nquery", "android_res_nsend",
}
# Imports that can reach other code or the kernel without naming it in the import table: shown for review.
INDIRECT = {"syscall", "dlopen", "android_dlopen_ext", "dlsym", "dlvsym", "system", "popen", "execl", "execle", "execlp", "execv", "execve", "execvp", "posix_spawn", "posix_spawnp"}
# What the libraries of Android's NDK that a native library may need are for; anything else is a finding.
SYSTEM_LIBRARIES = {
    "libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so", "libjnigraphics.so", "libEGL.so", "libGLESv2.so", "libGLESv3.so", "libz.so",
}
# Linux system calls of arm64 that can use the network (include/uapi/asm-generic/unistd.h).
ARM64_NETWORK_CALLS = {
    198: "socket", 199: "socketpair", 200: "bind", 201: "listen", 202: "accept", 203: "connect", 206: "sendto", 207: "recvfrom",
    211: "sendmsg", 212: "recvmsg", 242: "accept4", 243: "recvmmsg", 269: "sendmmsg", 425: "io_uring_setup", 426: "io_uring_enter",
}
ADDRESS = re.compile(rb"https?://[\x21-\x7e]{4,}")
JAVA_NETWORK = re.compile(
    rb"(?:(?:java|javax|android)[/.]net|org[/.]apache[/.]http|org[/.]chromium[/.]net|(?:com[/.]android[/.])?okhttp3?"
    rb"|com[/.]google[/.]android[/.](?:datatransport|gms)|com[/.]google[/.]firebase)[/.][A-Za-z0-9_/.$]*"
)
OTHER_GOOGLE_CLASS = re.compile(rb"\bcom[/.]google[/.](?!mediapipe|protobuf)[A-Za-z0-9_/.$]+")
LOGGER = re.compile(rb"[\x20-\x7e]*(?i:clearcut|playlog|telemetry|datatransport)[\x20-\x7e]*")
NAMED_LIBRARY = re.compile(rb"\blib[A-Za-z0-9_+\-.]+\.so\b")


class Elf:
    """The sections of an ELF file that the audit needs."""

    def __init__(self, data):
        if data[:4] != b"\x7fELF":
            raise ValueError("not an ELF file")
        self.data, self.wide, self.endian = data, data[4] == 2, "<" if data[5] == 1 else ">"
        self.machine, = struct.unpack_from(self.endian + "H", data, 0x12)
        if self.wide:
            offset, = struct.unpack_from(self.endian + "Q", data, 0x28)
            size, count = struct.unpack_from(self.endian + "HH", data, 0x3A)
            header = self.endian + "IIQQQQIIQQ"
        else:
            offset, = struct.unpack_from(self.endian + "I", data, 0x20)
            size, count = struct.unpack_from(self.endian + "HH", data, 0x2E)
            header = self.endian + "10I"
        # name, type, flags, address, offset, size, link, info, alignment, entry size
        self.sections = [struct.unpack_from(header, data, offset + index * size) for index in range(count)]
        self.imports, self.needed, tables = set(), [], 0
        for _, kind, _, _, start, length, link, _, _, entry in self.sections:
            if kind == 11:  # SHT_DYNSYM
                tables += 1
                for position in range(start, start + length, entry):
                    name, section = self.symbol(position)
                    if section == 0 and name:
                        self.imports.add(self.text(link, name))
            elif kind == 6:  # SHT_DYNAMIC
                tables += 1
                step, layout = (16, "QQ") if self.wide else (8, "II")
                for position in range(start, start + length, step):
                    tag, value = struct.unpack_from(self.endian + layout, data, position)
                    if tag == 1:  # DT_NEEDED
                        self.needed.append(self.text(link, value))
        if tables != 2 or not self.imports:
            raise ValueError("no import table found, so nothing can be said about it")

    def loaded(self):
        """The library's bytes, with the sections that Android does not load blanked out."""
        kept = bytearray(self.data)
        for _, kind, flags, _, start, length, *_ in self.sections:
            if kind not in (0, 8) and not flags & 2:  # neither empty nor SHF_ALLOC
                kept[start:start + length] = bytes(length)
        return bytes(kept)

    def symbol(self, position):
        if self.wide:
            name, _, _, section = struct.unpack_from(self.endian + "IBBH", self.data, position)
        else:
            name, _, _, _, _, section = struct.unpack_from(self.endian + "IIIBBH", self.data, position)
        return name, section

    def text(self, table, position):
        start = self.sections[table][4] + position
        return self.data[start:self.data.index(b"\0", start)].decode("ascii", "replace")

    def slots(self, function):
        """The addresses of the table entries through which the library calls an imported function."""
        found = set()
        for _, kind, _, _, start, length, link, _, _, entry in self.sections:
            if kind != 4 or not entry or not self.wide:  # SHT_RELA
                continue
            symbols = self.sections[link]
            for position in range(start, start + length, entry):
                target, info = struct.unpack_from(self.endian + "QQ", self.data, position)
                if info >> 32:
                    name, _ = self.symbol(symbols[4] + (info >> 32) * symbols[9])
                    if name and self.text(symbols[6], name) == function:
                        found.add(target)
        return found


def signed(value, bits):
    return value - (1 << bits) if value >> (bits - 1) else value


def arm64_system_calls(elf):
    """(numbers read, calls whose number could not be read) of an arm64 library's own system calls.

    A call is `bl syscall` with the number in register 0, or `svc #0` with the number in register 8.
    The number is read from the last instruction before it that puts a constant into that register.
    """
    slots, blocks = elf.slots("syscall"), []
    for _, kind, flags, address, start, length, *_ in elf.sections:
        if kind == 1 and flags & 4:  # code
            words = array.array("I", elf.data[start:start + length // 4 * 4])
            if sys.byteorder != "little":
                words.byteswap()
            blocks.append((address, words))
    # The short stubs that jump to an imported function: adrp x16, page; ldr x17, [x16, offset].
    stubs = set()
    for address, words in blocks:
        for index, word in enumerate(words):
            if word & 0x9F00001F == 0x90000010 and index + 1 < len(words) and words[index + 1] & 0xFFC003FF == 0xF9400211:
                page = signed((word >> 5 & 0x7FFFF) << 2 | word >> 29 & 3, 21) << 12
                if ((address + index * 4) & ~0xFFF) + page + (words[index + 1] >> 10 & 0xFFF) * 8 in slots:
                    stubs |= {address + index * 4, address + index * 4 - 4}  # some stubs begin with a landing instruction
    numbers, unread = collections.Counter(), 0
    for address, words in blocks:
        for index, word in enumerate(words):
            if word == 0xD4000001:
                register = 8
            elif word & 0x7C000000 == 0x14000000 and address + index * 4 + signed(word & 0x3FFFFFF, 26) * 4 in stubs:
                register = 0
            else:
                continue
            number = None
            for earlier in reversed(words[max(0, index - 24):index]):
                if earlier & 0x7F80001F == 0x52800000 | register:  # movz: a constant
                    number = (earlier >> 5 & 0xFFFF) << (earlier >> 21 & 3) * 16
                    break
                if earlier & 0x7FE0FFFF == 0x2A0003E0 | register:  # mov from another register
                    number = 0 if earlier >> 16 & 31 == 31 else None
                    break
                if earlier & 0xFC000000 == 0x94000000 or earlier & 0xFFFFFC1F in (0xD63F0000, 0xD65F0000):  # another call, or the end of a function
                    break
            if number is None:
                unread += 1
            else:
                numbers[number] += 1
    return numbers, unread


def dex_texts(data):
    """(every text of a DEX file, the names of the classes that it holds itself).

    The texts are the names of classes and methods, also of other libraries', and the strings of the code.
    """
    if data[:4] != b"dex\n":
        raise ValueError("not a DEX file")
    count, table, _, types = struct.unpack_from("<4I", data, 0x38)
    texts = []
    for position in struct.unpack_from(f"<{count}I", data, table):
        while data[position] & 0x80:  # the length, which the end mark makes unnecessary
            position += 1
        texts.append(data[position + 1:data.index(b"\0", position + 1)])
    count, table = struct.unpack_from("<II", data, 0x60)
    held = [struct.unpack_from("<I", data, table + 32 * index)[0] for index in range(count)]
    return texts, [texts[struct.unpack_from("<I", data, types + 4 * kind)[0]] for kind in held]


def names(pattern, data):
    return sorted({match.decode("ascii", "replace")[:160] for match in pattern.findall(data)})


class Review:
    """The findings of each kind, compared with the reasons in the configuration."""

    def __init__(self, config):
        self.config, self.problems, self.warnings, self.used = config, [], [], collections.defaultdict(set)

    def check(self, kind, where, library, found, what):
        reasons = self.config.get(kind)
        self.used[kind] |= {(library, name) for name in found}
        unexplained = [name for name in found if name not in ((reasons or {}).get(library) or {})]
        if unexplained:
            text = f"{where} {what} {', '.join(unexplained)}"
            (self.problems if reasons is not None else self.warnings).append(text)

    def leftovers(self):
        for kind, libraries in self.config.items():
            if isinstance(libraries, dict):
                for library, entries in libraries.items():
                    self.problems += [f"config/native-audit.json explains {name} for {library} ({kind}), which is not there" for name in entries if (library, name) not in self.used[kind]]


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("archives", nargs="+", type=pathlib.Path, help="APK, AAB or AAR files")
    parser.add_argument("--config", required=True, type=pathlib.Path)
    args = parser.parse_args()

    review = Review(json.loads(args.config.read_text(encoding="utf-8")))
    seen, dex_files, classes, calls_read, calls_unread, shown = 0, 0, 0, 0, 0, collections.defaultdict(list)
    dex_found = set()
    for path in args.archives:
        with zipfile.ZipFile(path) as archive:
            for entry in archive.namelist():
                if entry.endswith(".dex"):
                    dex_files += 1
                    texts, held = dex_texts(archive.read(entry))
                    classes += len(held)
                    dex_found |= {name for text in texts for name in names(JAVA_NETWORK, text)}
                    inside = sorted({name for text in held for name in names(JAVA_NETWORK, text)})
                    if inside:
                        review.problems.append(f"{path.name} {entry} holds the class {', '.join(inside)}")
                    continue
                match = LIBRARY.search(entry)
                if not match:
                    continue
                abi, library = match.groups()
                seen += 1
                data = archive.read(entry)
                where = f"{path.name} {abi}/{library}"
                try:
                    elf = Elf(data)
                    numbers, unread = arm64_system_calls(elf) if elf.machine == 183 else (None, 0)
                except (ValueError, struct.error, IndexError) as error:
                    review.problems.append(f"{where}: {error}")
                    continue
                network = sorted(elf.imports & NETWORK)
                texts = sorted(name for name in NETWORK - elf.imports if b"\0" + name.encode() + b"\0" in data)
                java, addresses = names(JAVA_NETWORK, data), names(ADDRESS, elf.loaded())
                review.check("networkImports", where, library, network, "imports")
                review.check("networkNames", where, library, texts, "names the function")
                review.check("javaClasses", where, library, java, "names the Java class")
                review.check("addresses", where, library, addresses, "names the address")
                others = sorted(set(elf.needed) - SYSTEM_LIBRARIES)
                if others:
                    review.problems.append(f"{where} needs {', '.join(others)}")
                if numbers is not None:
                    calls_read += sum(numbers.values())
                    calls_unread += unread
                    direct = [f"{ARM64_NETWORK_CALLS[number]} ({number})" for number in sorted(numbers) if number in ARM64_NETWORK_CALLS]
                    if direct:
                        review.problems.append(f"{where} makes the system call {', '.join(direct)}")
                facts = (
                    f"needs {', '.join(sorted(elf.needed))}; {len(elf.imports)} imports, network functions: {', '.join(network) or 'none'}; indirect: {', '.join(sorted(elf.imports & INDIRECT)) or 'none'}",
                    *([f"arm64 system calls made directly, number (times): {', '.join(f'{number} ({times})' for number, times in sorted(numbers.items())) or 'none'}; number not read: {unread}"] if numbers is not None else []),
                    *(f"names the function {name}" for name in texts),
                    *(f"names the Java class {name}" for name in java),
                    *(f"names the address {name}" for name in addresses),
                    *(f"names the address {name}, in a part that Android does not load" for name in names(ADDRESS, data) if name not in addresses),
                    *(f"names the class {name}" for name in names(OTHER_GOOGLE_CLASS, data)),
                    *(f"has the text {name}" for name in names(LOGGER, data)),
                    f"names the libraries {', '.join(names(NAMED_LIBRARY, data)) or 'none'}",
                )
                shown[(library, facts)].append(f"{path.name} {abi}")
    if dex_files:
        review.check("dexClasses", "the app's compiled code", "classes.dex", sorted(dex_found), "names")
    review.leftovers()
    if not seen:
        review.problems.append("no native library found in the archives")
    print("::group::What the native libraries and the compiled code import and name")
    for (library, facts), places in sorted(shown.items()):
        print(f"{library} ({', '.join(places)})")
        for fact in facts:
            print(f"  {fact}")
    print(f"compiled code ({dex_files} DEX files with {classes} classes)")
    for name in sorted(dex_found) or ["no network class"]:
        print(f"  names {name}")
    print("::endgroup::", flush=True)
    for level, texts in (("error", review.problems), ("warning", review.warnings)):
        for text in texts:
            print(f"::{level} title=TP-PRIV-02 native libraries::" + text.replace("%", "%25").replace("\n", "%0A")[:3000])
    if not review.problems:
        explained = sum(len(found) for found in review.used.values())
        print(
            f"::notice title=TP-PRIV-02 native libraries {'passed' if not review.warnings else 'has findings to review'}::"
            f"{seen} native libraries and {dex_files} DEX files read. No library imports a function that opens a connection, sends, receives or looks up a host name, "
            f"or needs a library outside Android's NDK, and none of the {classes} classes belongs to a network library. arm64 system calls made directly: {calls_read} read, none for the network; {calls_unread} not read. "
            f"{explained} findings, {'each with a reason in ' + args.config.name if not review.warnings else 'some without a reason yet'}."
        )
    return 1 if review.problems else 0


if __name__ == "__main__":
    sys.exit(main())
