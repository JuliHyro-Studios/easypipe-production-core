package org.julihyrostudio.easypipe.production.shared.network;

import org.julihyrostudio.easypipe.production.api.preview.DeadlockIssue;
import org.julihyrostudio.easypipe.production.api.preview.NetworkLogEntry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Thread-safe bounded ring buffer holding diagnostic logs for one pipe network.
 */
public final class NetworkLogBuffer {
    public static final int DEFAULT_CAPACITY = 128;

    private final int capacity;
    private final Deque<NetworkLogEntry> entries;

    public NetworkLogBuffer() {
        this(DEFAULT_CAPACITY);
    }

    public NetworkLogBuffer(int capacity) {
        this.capacity = Math.max(8, capacity);
        this.entries = new ArrayDeque<>(this.capacity);
    }

    public synchronized void append(DeadlockIssue.Severity severity, String source, String message) {
        if (entries.size() >= capacity) {
            entries.removeFirst();
        }
        entries.addLast(new NetworkLogEntry(System.currentTimeMillis(), severity, source, message));
    }

    public synchronized List<NetworkLogEntry> snapshot() {
        return List.copyOf(new ArrayList<>(entries));
    }

    public synchronized void clear() {
        entries.clear();
    }
}
