package org.julihyrostudio.easypipe.production.shared.network;

import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;

import java.util.List;
import java.util.UUID;

public record PipeSyncEvent(
        Type type,
        UUID bundleId,
        PipeItemStack stack,
        List<PipePos> route,
        double blocksPerTick,
        long startTick,
        boolean returning,
        boolean backpressured
) {
    public enum Type {
        LAUNCH,
        REROUTE,
        REVERSE,
        REMOVE,
        NETWORK_STATE
    }
}
