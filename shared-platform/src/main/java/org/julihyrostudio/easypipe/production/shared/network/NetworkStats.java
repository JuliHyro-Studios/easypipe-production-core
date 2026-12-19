package org.julihyrostudio.easypipe.production.shared.network;

public record NetworkStats(
        int totalPipes,
        int exportBuses,
        int importBuses,
        int disabledBuses,
        int activeBundles,
        boolean backpressured,
        int totalPipeUpgrades,
        int totalBusUpgrades,
        double avgSpeedBlocksPerTick,
        double maxSpeedBlocksPerTick
) {
}
