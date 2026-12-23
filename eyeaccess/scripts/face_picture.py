#!/usr/bin/env python3
"""A still portrait for the front camera of a test emulator (TEST_PLAN TP-REL-03).

With it, the release build's camera pipeline and face model can be tested on a real face in a real
picture. That shows that the face is found. It shows nothing about eye control: a picture looks
nowhere, and the accuracy of gaze can only be measured with people (Gates G2 and G3).

The picture is NASA's portrait of the astronaut Eileen Collins, as distributed with scikit-image,
which describes it as "No known copyright restrictions, released into the public domain"
(skimage/data/_fetchers.py). It is fetched when a test needs it, and checked. It is neither in this
repository nor in the app, and it must not appear in the store listing: the portrait of a real
person there could look like an endorsement.

Usage: python3 -I scripts/face_picture.py portrait.png
"""

import hashlib
import pathlib
import struct
import sys
import time
import urllib.error
import urllib.request
import zlib

SOURCE = "https://raw.githubusercontent.com/scikit-image/scikit-image/v0.25.2/skimage/data/astronaut.png"
SHA256 = "88431cd9653ccd539741b555fb0a46b61558b301d4110412b5bc28b5e3ea6cb5"

# A square with the face in its middle: left, top, side, in pixels. The face is then about a third
# as wide as the picture, as in a camera picture from the distance that EyeAccess asks for.
FACE = (92, 0, 266)
# Every pixel becomes a block of this size, so that the picture is not smaller than a camera frame.
ENLARGE = 4

SIGNATURE = b"\x89PNG\r\n\x1a\n"
BYTES_PER_PIXEL = 3


def fetch(attempts=4):
    """The original picture. A download can fail for a moment, so it is tried a few times."""
    for attempt in range(1, attempts + 1):
        try:
            with urllib.request.urlopen(SOURCE, timeout=60) as response:
                data = response.read()
            break
        except (urllib.error.URLError, TimeoutError):
            if attempt == attempts:
                raise
            time.sleep(2 ** attempt)
    found = hashlib.sha256(data).hexdigest()
    if found != SHA256:
        raise ValueError(f"{SOURCE} has the SHA-256 {found}, not {SHA256}")
    return data


def chunks(png):
    if not png.startswith(SIGNATURE):
        raise ValueError("not a PNG file")
    position = len(SIGNATURE)
    while position < len(png):
        length, kind = struct.unpack_from(">I4s", png, position)
        yield kind, png[position + 8:position + 8 + length]
        position += length + 12


def read(png):
    """(width, height, rows) of a PNG file with 8 bits for each of red, green and blue."""
    parts = list(chunks(png))
    width, height, depth, colour, _, _, interlace = struct.unpack(">IIBBBBB", dict(parts)[b"IHDR"])
    if (depth, colour, interlace) != (8, 2, 0):
        raise ValueError(f"unsupported PNG: depth {depth}, colour type {colour}, interlace {interlace}")
    data = zlib.decompress(b"".join(body for kind, body in parts if kind == b"IDAT"))
    size, rows, above = width * BYTES_PER_PIXEL, [], bytearray(width * BYTES_PER_PIXEL)
    for y in range(height):
        start = y * (size + 1)
        above = unfilter(data[start], bytearray(data[start + 1:start + 1 + size]), above)
        rows.append(above)
    return width, height, rows


def unfilter(kind, row, above):
    """Undoes the PNG filter of one row (PNG specification, section 9)."""
    for x in range(len(row) if kind else 0):
        left = row[x - BYTES_PER_PIXEL] if x >= BYTES_PER_PIXEL else 0
        up = above[x]
        corner = above[x - BYTES_PER_PIXEL] if x >= BYTES_PER_PIXEL else 0
        if kind == 1:
            guess = left
        elif kind == 2:
            guess = up
        elif kind == 3:
            guess = (left + up) // 2
        else:
            estimate = left + up - corner
            by_left, by_up, by_corner = abs(estimate - left), abs(estimate - up), abs(estimate - corner)
            guess = left if by_left <= by_up and by_left <= by_corner else up if by_up <= by_corner else corner
        row[x] = (row[x] + guess) & 0xFF
    return row


def write(rows):
    """A PNG file of rows of red, green and blue bytes."""
    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))

    header = struct.pack(">IIBBBBB", len(rows[0]) // BYTES_PER_PIXEL, len(rows), 8, 2, 0, 0, 0)
    body = zlib.compress(b"".join(b"\0" + bytes(row) for row in rows), 6)
    return SIGNATURE + chunk(b"IHDR", header) + chunk(b"IDAT", body) + chunk(b"IEND", b"")


def cut(rows, square, enlarge):
    left, top, side = square
    result = []
    for row in rows[top:top + side]:
        pixels = [bytes(row[x * BYTES_PER_PIXEL:(x + 1) * BYTES_PER_PIXEL]) for x in range(left, left + side)]
        result += [b"".join(pixel * enlarge for pixel in pixels)] * enlarge
    return result


def make(path):
    """Fetches the portrait and writes the square around its face to [path]."""
    _, _, rows = read(fetch())
    path.write_bytes(write(cut(rows, FACE, ENLARGE)))
    return path


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    print(f"{make(pathlib.Path(sys.argv[1]))} written")
