package org.julihyrostudio.easypipe.production.api.policy;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;

public record SinkSnapshot(
        PipePos pipePos,
        PipeDir dir,
        int priority,
        int distance,
        int availableCapacity
) {
}
