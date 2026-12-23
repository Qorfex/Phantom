package app.phantom.core;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** 32-byte header packet, see PROTOCOL.md. */
public final class Packet {
    public static final int HEADER = 32, MAX = 16384, HELLO = 1, HANDSHAKE = 2, DATA = 3;
    public final int type, ttl;
    public final long expires;
    public final byte[] id, payload;

    public Packet(int type, byte[] id, byte[] payload, int ttl, long expires) {
        if (type < HELLO || type > DATA || id.length != 16 || payload.length > MAX - HEADER
                || ttl < 0 || ttl > 255 || expires < 0) throw new IllegalArgumentException("invalid packet");
        this.type = type; this.id = id.clone(); this.payload = payload.clone();
        this.ttl = ttl; this.expires = expires;
    }

    public byte[] encode() {
        return ByteBuffer.allocate(HEADER + payload.length).put((byte) 1).put((byte) type).put((byte) ttl)
                .put((byte) 0).put(id).putLong(expires).putInt(payload.length).put(payload).array();
    }

    public static Packet decode(byte[] d) {
        if (d.length < HEADER || d.length > MAX) throw new IllegalArgumentException("bad size");
        ByteBuffer b = ByteBuffer.wrap(d);
        int version = b.get(), type = b.get(), ttl = b.get() & 0xff, flags = b.get();
        byte[] id = new byte[16];
        b.get(id);
        long expires = b.getLong();
        int length = b.getInt();
        if (version != 1 || flags != 0 || length != d.length - HEADER) throw new IllegalArgumentException("bad header");
        return new Packet(type, id, Arrays.copyOfRange(d, HEADER, d.length), ttl, expires);
    }
}
