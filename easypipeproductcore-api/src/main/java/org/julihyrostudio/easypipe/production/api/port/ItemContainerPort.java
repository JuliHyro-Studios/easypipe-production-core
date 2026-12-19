package org.julihyrostudio.easypipe.production.api.port;

import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;

public interface ItemContainerPort {
    int slotCount();

    PipeItemStack getStack(int slot);

    boolean canInsert(PipeItemStack stack);

    int remainingCapacity(PipeItemStack stack);

    PipeItemStack insert(PipeItemStack stack, boolean simulate);

    PipeItemStack extract(int maxAmount, boolean simulate);
}
