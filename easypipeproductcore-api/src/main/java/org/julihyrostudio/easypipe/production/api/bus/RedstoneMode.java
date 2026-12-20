package org.julihyrostudio.easypipe.production.api.bus;

/**
 * Redstone gating mode for standalone Storage Buses (zero conflict with pipe blocks).
 */
public enum RedstoneMode {
    ALWAYS,
    HIGH,
    LOW,
    PULSE;

    public boolean isActive(boolean powered, boolean risingEdge) {
        return switch (this) {
            case ALWAYS -> true;
            case HIGH -> powered;
            case LOW -> !powered;
            case PULSE -> risingEdge;
        };
    }

    public RedstoneMode next() {
        RedstoneMode[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }
}
