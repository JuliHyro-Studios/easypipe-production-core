package org.julihyrostudio.easypipe.production.api.attr;

public record PipeAttributes(
        String id,
        int tier,
        int level,
        double blocksPerTick,
        int maxBundleSize
) {
    public static final int MAX_LEVEL = 5;

    public PipeAttributes(String id, int tier, double blocksPerTick, int maxBundleSize) {
        this(id, tier, 1, blocksPerTick, maxBundleSize);
    }

    public PipeAttributes {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (tier < 1) {
            throw new IllegalArgumentException("tier must be >= 1");
        }
        if (level < 1) {
            throw new IllegalArgumentException("level must be >= 1");
        }
        if (blocksPerTick <= 0.0) {
            throw new IllegalArgumentException("blocksPerTick must be > 0");
        }
        if (maxBundleSize < 1) {
            throw new IllegalArgumentException("maxBundleSize must be >= 1");
        }
    }

    public boolean canUpgrade() {
        return level < MAX_LEVEL;
    }

    public PipeAttributes upgraded(int levelsToAdd) {
        int step = Math.max(1, levelsToAdd);
        int newLevel = Math.min(MAX_LEVEL, level + step);
        if (newLevel == level) {
            return this;
        }
        int delta = newLevel - level;
        double newSpeed = Math.min(2.0, blocksPerTick + 0.10 * delta);
        int newBundle = Math.min(64, maxBundleSize + 8 * delta);
        return new PipeAttributes(id, tier, newLevel, newSpeed, newBundle);
    }
}
