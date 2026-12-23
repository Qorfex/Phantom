"""Reference for PROTOCOL.md framing, used to cross-check the future Rust code. No encryption here."""
import struct

HEADER = struct.Struct(">BBBB16sQI")
FRAG = struct.Struct(">BBHHH")
MAX_PACKET = 16384
TYPES = {1, 2, 3}

def encode(ptype, message_id, payload, ttl=0, expires=0):
    if ptype not in TYPES or len(message_id) != 16 or HEADER.size + len(payload) > MAX_PACKET:
        raise ValueError("invalid packet")
    return HEADER.pack(1, ptype, ttl, 0, message_id, expires, len(payload)) + payload

def decode(data):
    if not HEADER.size <= len(data) <= MAX_PACKET:
        raise ValueError("bad size")
    ver, ptype, ttl, flags, mid, expires, n = HEADER.unpack_from(data)
    if ver != 1 or ptype not in TYPES or flags or expires >= 1 << 63 or n != len(data) - HEADER.size:
        raise ValueError("bad header")
    return ptype, mid, data[HEADER.size:], ttl, expires

def fragment(packet, transfer_id, mtu):
    room = min(mtu - 3, 512) - FRAG.size
    if room < 1 or not 0 < len(packet) <= MAX_PACKET:
        raise ValueError("cannot fragment")
    parts = [packet[i:i + room] for i in range(0, len(packet), room)]
    return [FRAG.pack(1, 0, transfer_id, i, len(parts)) + p for i, p in enumerate(parts)]

class Reassembler:
    """One transfer."""
    def __init__(self):
        self.key, self.parts, self.size = None, {}, 0

    def add(self, frame):
        if not FRAG.size < len(frame) <= 512:
            raise ValueError("short frame")
        ver, reserved, tid, index, count = FRAG.unpack_from(frame)
        data = frame[FRAG.size:]
        if ver != 1 or reserved or index >= count or count > (MAX_PACKET + 11) // 12:
            raise ValueError("bad fragment")
        if self.key is None:
            self.key = (tid, count)
        if self.key != (tid, count) or self.parts.get(index, data) != data:
            raise ValueError("conflicting fragment")
        if index not in self.parts:
            if self.size + len(data) > MAX_PACKET:
                raise ValueError("too large")
            self.parts[index] = data
            self.size += len(data)
        if len(self.parts) == count:
            return b"".join(self.parts[i] for i in range(count))
        return None
