"""Host names in a recording of network packets (a pcap file), for the network audit TP-PRIV-04.

Reads what `emulator -tcpdump <file>` writes and finds, without decrypting anything:

  * the names that were asked of the DNS server, with the addresses it answered;
  * the server names of TLS connections (the SNI extension of the ClientHello message).

Used by release_check.py. Names over QUIC, DNS over TLS or Encrypted Client Hello are not visible
here; the DNS answers cover a QUIC connection's address all the same.
"""

import collections
import ipaddress
import struct

ETHERNET, RAW_IP, LINUX_COOKED, LINUX_COOKED_2 = 1, 101, 113, 276
TCP, UDP = 6, 17
DNS_ADDRESS_TYPES = {1: 4, 28: 16}
MAX_HELLO = 1 << 15


def packets(path):
    """Yields (time in seconds, link type, packet) for each packet of a classic pcap file."""
    data = path.read_bytes()
    formats = {
        b"\xd4\xc3\xb2\xa1": ("<", 1e-6), b"\xa1\xb2\xc3\xd4": (">", 1e-6),
        b"\x4d\x3c\xb2\xa1": ("<", 1e-9), b"\xa1\xb2\x3c\x4d": (">", 1e-9),
    }
    if data[:4] not in formats:
        raise ValueError(f"{path} is not a pcap file (it starts with {data[:4].hex() or 'nothing'})")
    order, fraction = formats[data[:4]]
    link = struct.unpack(order + "I", data[20:24])[0] & 0x0FFFFFFF
    offset = 24
    while offset + 16 <= len(data):
        seconds, part, kept, _ = struct.unpack(order + "IIII", data[offset:offset + 16])
        offset += 16
        if offset + kept > len(data):
            break  # The recording ended in the middle of a packet.
        yield seconds + part * fraction, link, data[offset:offset + kept]
        offset += kept


def ip_payload(link, packet):
    """(source, destination, protocol, payload) of an IP packet, or None for anything else."""
    if link == ETHERNET:
        kind, start = packet[12:14], 14
        while kind == b"\x81\x00":  # A VLAN tag.
            kind, start = packet[start + 2:start + 4], start + 4
        if kind not in (b"\x08\x00", b"\x86\xdd"):
            return None
        packet = packet[start:]
    elif link == LINUX_COOKED:
        packet = packet[16:]
    elif link == LINUX_COOKED_2:
        packet = packet[20:]
    elif link != RAW_IP:
        return None
    if len(packet) < 20:
        return None
    if packet[0] >> 4 == 4:
        header = (packet[0] & 0x0F) * 4
        total = struct.unpack(">H", packet[2:4])[0] or len(packet)
        if struct.unpack(">H", packet[6:8])[0] & 0x1FFF:
            return None  # A later fragment has no ports.
        return packet[12:16], packet[16:20], packet[9], packet[header:total]
    if packet[0] >> 4 == 6 and len(packet) >= 40:
        protocol, body = packet[6], packet[40:40 + struct.unpack(">H", packet[4:6])[0]]
        while protocol in (0, 43, 60) and len(body) >= 8:  # Hop-by-hop, routing and destination options.
            protocol, body = body[0], body[(body[1] + 1) * 8:]
        return packet[8:24], packet[24:40], protocol, body
    return None


def dns_name(message, offset):
    """The name at [offset] of a DNS message, and the offset after it."""
    labels, end, jumps = [], None, 0
    while offset < len(message):
        length = message[offset]
        if length & 0xC0 == 0xC0:
            if end is None:
                end = offset + 2
            offset = struct.unpack(">H", message[offset:offset + 2])[0] & 0x3FFF
            jumps += 1
            if jumps > 32:
                raise ValueError("a loop in a DNS name")
        elif length == 0:
            return ".".join(labels), end if end is not None else offset + 1
        else:
            labels.append(message[offset + 1:offset + 1 + length].decode("ascii", "replace"))
            offset += 1 + length
    raise ValueError("a cut DNS name")


def dns_message(message):
    """(is an answer, the names asked, the addresses answered) of a DNS message."""
    _, flags, questions, answers = struct.unpack(">HHHH", message[:8])
    offset, names, addresses = 12, [], []
    for _ in range(questions):
        name, offset = dns_name(message, offset)
        names.append(name.lower())
        offset += 4
    if flags & 0x8000:
        for _ in range(answers):
            _, offset = dns_name(message, offset)
            kind, _, _, length = struct.unpack(">HHIH", message[offset:offset + 10])
            value = message[offset + 10:offset + 10 + length]
            if DNS_ADDRESS_TYPES.get(kind) == len(value):
                addresses.append(str(ipaddress.ip_address(value)))
            offset += 10 + length
    return bool(flags & 0x8000), names, addresses


def server_name(stream):
    """The server name in a TLS ClientHello at the start of a connection, or None."""
    hello, offset = b"", 0
    while offset + 5 <= len(stream) and stream[offset] == 22:  # Handshake records.
        length = struct.unpack(">H", stream[offset + 3:offset + 5])[0]
        hello += stream[offset + 5:offset + 5 + length]
        offset += 5 + length
        if len(hello) >= 4 and len(hello) >= 4 + int.from_bytes(hello[1:4], "big"):
            break
    if len(hello) < 42 or hello[0] != 1:
        return None
    offset = 38
    offset += 1 + hello[offset]  # Session ID.
    offset += 2 + struct.unpack(">H", hello[offset:offset + 2])[0]  # Cipher suites.
    offset += 1 + hello[offset]  # Compression methods.
    end = offset + 2 + struct.unpack(">H", hello[offset:offset + 2])[0]
    offset += 2
    while offset + 4 <= min(end, len(hello)):
        kind, length = struct.unpack(">HH", hello[offset:offset + 4])
        if kind == 0:
            size = struct.unpack(">H", hello[offset + 7:offset + 9])[0]
            return hello[offset + 9:offset + 9 + size].decode("ascii", "replace").lower()
        offset += 4 + length
    return None


Names = collections.namedtuple("Names", "asked by_address packets first last")


def read_names(path):
    """
    Everything a recording says about names. `asked`: name -> time of the first question or TLS
    connection. `by_address`: IP address -> the names it was the answer or the server for.
    """
    asked, by_address, streams = {}, collections.defaultdict(set), {}
    count, first, last = 0, None, None
    for time, link, packet in packets(path):
        count += 1
        first, last = time if first is None else first, time
        found = ip_payload(link, packet)
        if found is None:
            continue
        source, destination, protocol, body = found
        try:
            if protocol == UDP and len(body) > 20:
                ports = struct.unpack(">HH", body[:4])
                if 53 in ports:
                    is_answer, names, addresses = dns_message(body[8:])
                    for name in names:
                        asked.setdefault(name, time)
                        if is_answer:
                            for address in addresses:
                                by_address[address].add(name)
            elif protocol == TCP and len(body) >= 20:
                source_port, port, sequence = struct.unpack(">HHI", body[:8])
                if port != 443:
                    continue
                key = (source, source_port, destination)
                if body[13] & 0x02:  # SYN: a new connection.
                    streams[key] = [sequence + 1, {}, time]
                data = body[(body[12] >> 4) * 4:]
                if data and key in streams:
                    start = (sequence - streams[key][0]) & 0xFFFFFFFF
                    if start < MAX_HELLO:
                        streams[key][1].setdefault(start, data)
        except (ValueError, struct.error, IndexError):
            continue  # A cut or unusual packet says nothing.
        if protocol == TCP and key in streams and streams[key][1]:
            note_server_name(streams[key], destination, asked, by_address)
    return Names(asked, dict(by_address), count, first, last)


def note_server_name(stream, destination, asked, by_address):
    """Adds the server name of a connection once its ClientHello is complete."""
    _, parts, time = stream
    data, position = b"", 0
    while position in parts:
        data += parts[position]
        position = len(data)
    try:
        name = server_name(data)
    except (struct.error, IndexError):
        return  # Not complete yet.
    if name:
        asked.setdefault(name, time)
        by_address[str(ipaddress.ip_address(destination))].add(name)
        parts.clear()
