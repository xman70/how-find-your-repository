#!/usr/bin/env python3
"""TEST_PLAN TP-PRIV-02, native part: can the app's native libraries use the network themselves?

The dependency audit reads the names of the libraries, and the manifest audit their permissions.
Neither sees what compiled C++ code does. MediaPipe's native library, for example, has a usage
logger of Google's inside (ADR-020), and since Phase 5 the app has the INTERNET permission for its
browser. A native library can only open a connection itself through functions of Android's C
library, and it must import those by name. This script reads the import tables:

  * no native library may import a function that opens a connection, sends, receives or looks up a
    host name, unless config/native-audit.json explains why;
  * no native library may need another library that does so for it (libcurl, libssl and the like);
  * the web addresses, the Google classes and the other libraries that a library names are listed
    for review, since it could also ask Java code to send something. The packet counter of
    scripts/release_check.py is the check of what really happens (TP-PRIV-04).

Usage:
  python3 -I scripts/audit_native.py --config config/native-audit.json app-release.aab [more.apk ...]
"""

import argparse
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
# What the libraries of Android's NDK that a native library may need are for; anything else is a finding.
SYSTEM_LIBRARIES = {
    "libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so", "libjnigraphics.so", "libEGL.so", "libGLESv2.so", "libGLESv3.so", "libz.so",
}
ADDRESS = re.compile(rb"https?://[\x21-\x7e]{4,}")
GOOGLE_CLASS = re.compile(rb"\bcom[/.]google[/.](?:android[/.](?:gms|datatransport|libraries)|firebase)[A-Za-z0-9_/.$]*")
LOGGER = re.compile(rb"[\x20-\x7e]*(?i:clearcut|playlog|telemetry|datatransport)[\x20-\x7e]*")
NAMED_LIBRARY = re.compile(rb"\blib[A-Za-z0-9_+\-.]+\.so\b")


def dynamic_facts(data):
    """(imported function names, needed libraries) of an ELF file, from its section headers."""
    if data[:4] != b"\x7fELF":
        raise ValueError("not an ELF file")
    wide, endian = data[4] == 2, "<" if data[5] == 1 else ">"
    if wide:
        offset, = struct.unpack_from(endian + "Q", data, 0x28)
        size, count = struct.unpack_from(endian + "HH", data, 0x3A)
        header, picks = endian + "IIQQQQIIQQ", (1, 4, 5, 6, 9)
    else:
        offset, = struct.unpack_from(endian + "I", data, 0x20)
        size, count = struct.unpack_from(endian + "HH", data, 0x2E)
        header, picks = endian + "10I", (1, 4, 5, 6, 9)
    sections = []
    for index in range(count):
        fields = struct.unpack_from(header, data, offset + index * size)
        sections.append(tuple(fields[pick] for pick in picks))  # type, offset, size, link, entry size

    def text(table, position):
        start = sections[table][1] + position
        return data[start:data.index(b"\0", start)].decode("ascii", "replace")

    imports, needed, tables = set(), [], 0
    for kind, start, length, link, entry in sections:
        if kind == 11:  # SHT_DYNSYM
            tables += 1
            for position in range(start, start + length, entry):
                if wide:
                    name, _, _, section = struct.unpack_from(endian + "IBBH", data, position)
                else:
                    name, _, _, _, _, section = struct.unpack_from(endian + "IIIBBH", data, position)
                if section == 0 and name:
                    imports.add(text(link, name))
        elif kind == 6:  # SHT_DYNAMIC
            tables += 1
            step, layout = (16, "QQ") if wide else (8, "II")
            for position in range(start, start + length, step):
                tag, value = struct.unpack_from(endian + layout, data, position)
                if tag == 1:  # DT_NEEDED
                    needed.append(text(link, value))
    if tables != 2 or not imports:
        raise ValueError("no import table found, so nothing can be said about it")
    return imports, needed


def names(pattern, data):
    return sorted({match.decode("ascii", "replace")[:160] for match in pattern.findall(data)})


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("archives", nargs="+", type=pathlib.Path, help="APK, AAB or AAR files")
    parser.add_argument("--config", required=True, type=pathlib.Path)
    args = parser.parse_args()

    allowed = json.loads(args.config.read_text(encoding="utf-8"))["networkImports"]
    problems, used, seen, shown = [], set(), 0, collections.defaultdict(list)
    for path in args.archives:
        with zipfile.ZipFile(path) as archive:
            for entry in archive.namelist():
                match = LIBRARY.search(entry)
                if not match:
                    continue
                abi, library = match.groups()
                seen += 1
                data = archive.read(entry)
                try:
                    imports, needed = dynamic_facts(data)
                except (ValueError, struct.error) as error:
                    problems.append(f"{path.name} {abi}/{library}: {error}")
                    continue
                network = sorted(imports & NETWORK)
                unexplained = [name for name in network if name not in allowed.get(library, {})]
                used |= {(library, name) for name in network}
                if unexplained:
                    problems.append(f"{path.name} {abi}/{library} imports {', '.join(unexplained)}")
                others = sorted(set(needed) - SYSTEM_LIBRARIES)
                if others:
                    problems.append(f"{path.name} {abi}/{library} needs {', '.join(others)}")
                facts = (
                    f"needs {', '.join(sorted(needed))}; {len(imports)} imports, network functions: {', '.join(network) or 'none'}",
                    *(f"names the address {name}" for name in names(ADDRESS, data)),
                    *(f"names the class {name}" for name in names(GOOGLE_CLASS, data)),
                    *(f"has the text {name}" for name in names(LOGGER, data)),
                    f"names the libraries {', '.join(names(NAMED_LIBRARY, data)) or 'none'}",
                )
                shown[(library, facts)].append(f"{path.name} {abi}")
    for library, functions in allowed.items():
        problems += [f"config/native-audit.json allows {name} for {library}, which does not import it" for name in functions if (library, name) not in used]
    if not seen:
        problems.append("no native library found in the archives")
    print("::group::What the native libraries import and name")
    for (library, facts), places in sorted(shown.items()):
        print(f"{library} ({', '.join(places)})")
        for fact in facts:
            print(f"  {fact}")
    print("::endgroup::", flush=True)
    for problem in problems:
        print("::error title=TP-PRIV-02 native libraries::" + problem.replace("%", "%25").replace("\n", "%0A"))
    if not problems:
        print(f"::notice title=TP-PRIV-02 native libraries passed::{seen} native libraries read; none imports a function that opens a connection, sends, receives or looks up a host name, and none needs a library outside Android's NDK" + (f", apart from {len(used)} imports explained in {args.config.name}" if used else ""))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
