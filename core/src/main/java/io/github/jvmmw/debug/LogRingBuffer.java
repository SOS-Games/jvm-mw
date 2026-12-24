package io.github.jvmmw.debug;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Bounded ring of recent log lines for the debug window Log
 * tab. Keeps the newest {@code capacity} lines, oldest first;
 * adding past the bound drops the oldest. Thread-safe: the
 * logger may run on the render thread while the window reads
 * on the same thread, but load workers log too.
 */
public final class LogRingBuffer {
    private final int capacity;
    private final ArrayDeque<String> lines = new ArrayDeque<>();

    public LogRingBuffer(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
    }

    public synchronized void add(String line) {
        lines.addLast(line == null ? "" : line);
        while (lines.size() > capacity) {
            lines.removeFirst();
        }
    }

    /** Oldest-first snapshot copy. */
    public synchronized List<String> lines() {
        return new ArrayList<>(lines);
    }

    public synchronized int size() {
        return lines.size();
    }
}
