package dev.nexora.core;

/** Counts physical clicks in a sliding one-second window without allocating. */
public final class ClickCounter {
    private final long[] times = new long[128];
    private int head, size;

    public void click(long nowMs) {
        times[head] = nowMs;
        head = (head + 1) % times.length;
        if (size < times.length) size++;
    }

    public int cps(long nowMs) {
        while (size > 0 && nowMs - times[Math.floorMod(head - size, times.length)] >= 1000) size--;
        return size;
    }
}
