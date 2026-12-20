package org.julihyrostudio.easypipe.production.api.bus;

/**
 * Built-in item distribution modes selectable per bus or network.
 */
public enum DistributionMode {
    EVEN_SPLIT,
    ROUND_ROBIN,
    NEAREST_FIRST,
    FARTHEST_FIRST,
    PRIORITY_FIRST;

    public DistributionMode next() {
        DistributionMode[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }
}
