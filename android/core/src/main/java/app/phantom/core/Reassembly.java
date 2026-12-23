package app.phantom.core;

import java.util.*;

/** Bounded per-peer reassembly. Expiry is checked whenever a frame arrives. */
public final class Reassembly {
    public static final int MAX_PEERS = 4;
    public static final long TIMEOUT_MS = 30_000;

    private static final class Entry {
        final Fragments fragments = new Fragments();
        final long started;
        Entry(long now) { started = now; }
    }

    private final Map<String, Entry> entries = new HashMap<>();

    /** Returns a whole packet or null. A bad frame discards that peer's transfer and throws. */
    public byte[] add(String peer, byte[] frame, long nowMs) {
        entries.values().removeIf(e -> nowMs - e.started >= TIMEOUT_MS);
        Entry entry = entries.get(peer);
        if (entry == null) {
            if (entries.size() >= MAX_PEERS) throw new IllegalArgumentException("too many incomplete transfers");
            entry = new Entry(nowMs);
            entries.put(peer, entry);
        }
        try {
            byte[] whole = entry.fragments.add(frame);
            if (whole != null) entries.remove(peer);
            return whole;
        } catch (IllegalArgumentException e) {
            entries.remove(peer);
            throw e;
        }
    }

    public void drop(String peer) { entries.remove(peer); }
    public void clear() { entries.clear(); }
    public int pending() { return entries.size(); }
}
