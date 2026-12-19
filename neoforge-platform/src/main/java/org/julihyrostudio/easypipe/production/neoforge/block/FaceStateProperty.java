package org.julihyrostudio.easypipe.production.neoforge.block;

import net.minecraft.util.StringRepresentable;
import org.julihyrostudio.easypipe.production.api.model.FaceState;

public enum FaceStateProperty implements StringRepresentable {
    NONE(FaceState.NONE),
    PIPE(FaceState.PIPE),
    EXPORT(FaceState.EXPORT),
    IMPORT(FaceState.IMPORT),
    DISABLED(FaceState.DISABLED);

    private final FaceState apiState;

    FaceStateProperty(FaceState apiState) {
        this.apiState = apiState;
    }

    public FaceState toApi() {
        return apiState;
    }

    public static FaceStateProperty fromApi(FaceState state) {
        return switch (state) {
            case NONE -> NONE;
            case PIPE -> PIPE;
            case EXPORT -> EXPORT;
            case IMPORT -> IMPORT;
            case DISABLED -> DISABLED;
        };
    }

    @Override
    public String getSerializedName() {
        return apiState.serializedName();
    }
}
