package org.julihyrostudio.easypipe.production.api.attr;

public record PortAttributes(
        int level,
        int transferIntervalTicks,
        int maxTransferCount,
        int priority
) {
    public static final int MAX_LEVEL = 5;
    public static final PortAttributes DEFAULT_BUS = new PortAttributes(1, 20, 4, 0);

    public PortAttributes {
        if (level < 1) {
            throw new IllegalArgumentException("level must be >= 1");
        }
        if (transferIntervalTicks < 1) {
            throw new IllegalArgumentException("transferIntervalTicks must be >= 1");
        }
        if (maxTransferCount < 1) {
            throw new IllegalArgumentException("maxTransferCount must be >= 1");
        }
    }

    public boolean canUpgrade() {
        return level < MAX_LEVEL;
    }

    public PortAttributes upgraded(int levelsToAdd) {
        int step = Math.max(1, levelsToAdd);
        int newLevel = Math.min(MAX_LEVEL, level + step);
        if (newLevel == level) {
            return this;
        }
        int delta = newLevel - level;
        int newInterval = Math.max(2, transferIntervalTicks - 4 * delta);
        int newCount = Math.min(64, maxTransferCount + 8 * delta);
        return new PortAttributes(newLevel, newInterval, newCount, priority);
    }
}
