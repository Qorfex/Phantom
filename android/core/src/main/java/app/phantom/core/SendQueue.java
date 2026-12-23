package app.phantom.core;

import java.util.*;

/** One frame in flight at a time, bounded, with limited retries. Not thread safe. */
public final class SendQueue {
    public static final int MAX_FRAMES = 3000, MAX_ATTEMPTS = 5;
    private final ArrayDeque<byte[]> waiting = new ArrayDeque<>();
    private byte[] inFlight;
    private int attempts;

    /** Accepts the whole transfer or none of it. */
    public boolean offer(List<byte[]> frames) {
        if (waiting.size() + frames.size() > MAX_FRAMES) return false;
        waiting.addAll(frames);
        return true;
    }

    /** The next frame to transmit, or null if one is in flight or nothing waits. */
    public byte[] next() {
        if (inFlight != null) return null;
        inFlight = waiting.poll();
        attempts = inFlight == null ? 0 : 1;
        return inFlight;
    }

    public void sent() { inFlight = null; }

    /** The same frame again, or null when it has failed MAX_ATTEMPTS times. */
    public byte[] retry() {
        if (inFlight == null || attempts >= MAX_ATTEMPTS) return null;
        attempts++;
        return inFlight;
    }

    public int attempts() { return attempts; }
}
