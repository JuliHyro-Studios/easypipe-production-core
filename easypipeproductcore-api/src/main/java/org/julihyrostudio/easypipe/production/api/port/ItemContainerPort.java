package org.julihyrostudio.easypipe.production.api.port;

import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;

import java.util.function.Predicate;

public interface ItemContainerPort {
    int slotCount();

    PipeItemStack getStack(int slot);

    boolean canInsert(PipeItemStack stack);

    int remainingCapacity(PipeItemStack stack);

    PipeItemStack insert(PipeItemStack stack, boolean simulate);

    PipeItemStack extract(int maxAmount, boolean simulate);

    default PipeItemStack extractMatching(int maxAmount, boolean simulate, Predicate<PipeItemStack> filter) {
        PipeItemStack peek = extract(maxAmount, true);
        if (peek.isEmpty() || (filter != null && !filter.test(peek))) {
            return PipeItemStack.EMPTY;
        }
        return simulate ? peek : extract(maxAmount, false);
    }
}
