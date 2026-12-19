package org.julihyrostudio.easypipe.production.api.preview;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;

import java.util.List;

/**
 * Pure-Java diagnostic or deadlock issue displayed in the 3D Preview and Diagnostics tab.
 */
public record DeadlockIssue(
        String code,
        Severity severity,
        String message,
        List<PipePos> affectedPositions,
        List<PipeDir> affectedFaces,
        List<PreviewAction> quickActions
) {
    public enum Severity {
        INFO,
        WARNING,
        DEADLOCK
    }

    public DeadlockIssue {
        code = code == null ? "UNKNOWN" : code;
        severity = severity == null ? Severity.INFO : severity;
        message = message == null ? "" : message;
        affectedPositions = affectedPositions == null ? List.of() : List.copyOf(affectedPositions);
        affectedFaces = affectedFaces == null ? List.of() : List.copyOf(affectedFaces);
        quickActions = quickActions == null ? List.of() : List.copyOf(quickActions);
    }
}
