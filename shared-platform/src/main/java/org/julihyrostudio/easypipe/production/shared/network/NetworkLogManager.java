package org.julihyrostudio.easypipe.production.shared.network;

import org.julihyrostudio.easypipe.production.api.preview.DeadlockIssue;
import org.julihyrostudio.easypipe.production.api.preview.NetworkLogEntry;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure-Java registry of per-network log ring buffers keyed by network identity string.
 */
public final class NetworkLogManager {
    private final Map<String, NetworkLogBuffer> buffers = new ConcurrentHashMap<>();

    public void log(String networkKey, DeadlockIssue.Severity severity, String source, String message) {
        if (networkKey == null || networkKey.isEmpty()) {
            return;
        }
        buffers.computeIfAbsent(networkKey, k -> new NetworkLogBuffer()).append(severity, source, message);
    }

    public List<NetworkLogEntry> getLogs(String networkKey) {
        NetworkLogBuffer buf = buffers.get(networkKey);
        return buf == null ? List.of() : buf.snapshot();
    }

    public void clear(String networkKey) {
        NetworkLogBuffer buf = buffers.get(networkKey);
        if (buf != null) {
            buf.clear();
        }
    }

    public void clearAllForTest() {
        buffers.clear();
    }
}
