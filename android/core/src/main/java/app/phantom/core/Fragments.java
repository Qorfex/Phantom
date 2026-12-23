package app.phantom.core;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.*;

/** MAX_FRAGMENTS follows from MAX bytes at the minimum MTU of 23 (12 data bytes per frame).
 * Splits packets into BLE frames and reassembles one transfer at a time per instance. */
public final class Fragments {
    private static final int HEADER = 8, MAX_FRAME = 512, MAX_FRAGMENTS = (Packet.MAX + 11) / 12;
    private int transfer = -1, count, size;
    private final Map<Integer, byte[]> parts = new HashMap<>();

    public static List<byte[]> split(byte[] packet, int transferId, int mtu) {
        int room = Math.min(mtu - 3, 512) - HEADER;
        if (room < 1 || packet.length == 0 || packet.length > Packet.MAX || transferId < 0 || transferId > 0xffff)
            throw new IllegalArgumentException("cannot fragment");
        int total = (packet.length + room - 1) / room;
        List<byte[]> frames = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            int from = i * room, n = Math.min(room, packet.length - from);
            frames.add(ByteBuffer.allocate(HEADER + n).put((byte) 1).put((byte) 0).putShort((short) transferId)
                    .putShort((short) i).putShort((short) total).put(packet, from, n).array());
        }
        return frames;
    }

    /** Returns the whole packet when complete, otherwise null. */
    public byte[] add(byte[] frame) {
        if (frame.length <= HEADER || frame.length > MAX_FRAME) throw new IllegalArgumentException("bad frame size");
        ByteBuffer b = ByteBuffer.wrap(frame);
        int version = b.get(), reserved = b.get(), tid = b.getShort() & 0xffff;
        int index = b.getShort() & 0xffff, total = b.getShort() & 0xffff;
        if (version != 1 || reserved != 0 || index >= total || total > MAX_FRAGMENTS)
            throw new IllegalArgumentException("bad fragment");
        if (transfer < 0) { transfer = tid; count = total; }
        byte[] data = Arrays.copyOfRange(frame, HEADER, frame.length);
        byte[] old = parts.get(index);
        if (tid != transfer || total != count || (old != null && !Arrays.equals(old, data)))
            throw new IllegalArgumentException("conflicting fragment");
        if (old == null) {
            if (size + data.length > Packet.MAX) throw new IllegalArgumentException("too large");
            parts.put(index, data);
            size += data.length;
        }
        if (parts.size() < count) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream(size);
        for (int i = 0; i < count; i++) out.writeBytes(parts.get(i));
        return out.toByteArray();
    }
}
