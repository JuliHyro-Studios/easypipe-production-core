package org.julihyrostudio.easypipe.production.api.preview;

/**
 * Pure-Java per-network diagnostic log entry stored in a bounded ring buffer.
 */
public record NetworkLogEntry(
        long epochMillis,
        DeadlockIssue.Severity severity,
        String source,
        String message
) {
    public NetworkLogEntry {
        severity = severity == null ? DeadlockIssue.Severity.INFO : severity;
        source = source == null ? "SYSTEM" : source;
        message = message == null ? "" : message;
    }
}
