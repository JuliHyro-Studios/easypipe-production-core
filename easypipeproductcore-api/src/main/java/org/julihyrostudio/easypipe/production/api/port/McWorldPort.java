package org.julihyrostudio.easypipe.production.api.port;

import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;

import java.util.Optional;

public interface McWorldPort {
    long gameTime();

    boolean isClientSide();

    boolean isLoaded(PipePos pos);

    boolean isPipe(PipePos pos);

    PipeAttributes getPipeAttributes(PipePos pos);

    FaceState getFaceState(PipePos pos, PipeDir dir);

    PortAttributes getPortAttributes(PipePos pos, PipeDir dir);

    default boolean isPortActive(PipePos pos, PipeDir dir) {
        return true;
    }

    default boolean acceptsItem(PipePos pos, PipeDir dir, PipeItemStack stack) {
        return true;
    }

    Optional<ItemContainerPort> resolveContainer(PipePos containerPos, PipeDir accessFace);

    void dropItem(PipePos pos, PipeItemStack stack);

    ChunkTicketPort chunkTickets();
}
