package org.julihyrostudio.easypipe.production.api.policy;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;

public record AllocationPlan(
        PipePos sinkPipePos,
        PipeDir sinkDir,
        int amount
) {
}
