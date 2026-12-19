package org.julihyrostudio.easypipe.production.api.model;

public enum FaceState {
    NONE,
    PIPE,
    EXPORT,
    IMPORT,
    DISABLED;

    public boolean isContainerBus() {
        return this == EXPORT || this == IMPORT || this == DISABLED;
    }

    public boolean isConnected() {
        return this != NONE;
    }

    public FaceState nextBusMode() {
        return switch (this) {
            case EXPORT -> IMPORT;
            case IMPORT -> DISABLED;
            case DISABLED -> EXPORT;
            default -> EXPORT;
        };
    }

    public String serializedName() {
        return name().toLowerCase();
    }
}
