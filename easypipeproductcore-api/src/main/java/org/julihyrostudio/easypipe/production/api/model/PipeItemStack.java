package org.julihyrostudio.easypipe.production.api.model;

import java.util.Objects;

public record PipeItemStack(String itemId, int count, int maxStackSize, int componentHash) {
    public static final PipeItemStack EMPTY = new PipeItemStack("", 0, 64, 0);

    public PipeItemStack {
        Objects.requireNonNull(itemId, "itemId");
        if (count < 0) {
            throw new IllegalArgumentException("count must be >= 0");
        }
        if (maxStackSize <= 0) {
            maxStackSize = 64;
        }
    }

    public boolean isEmpty() {
        return itemId.isEmpty() || count <= 0;
    }

    public boolean matchesItem(PipeItemStack other) {
        if (this.isEmpty() || other == null || other.isEmpty()) {
            return false;
        }
        return this.itemId.equals(other.itemId) && this.componentHash == other.componentHash;
    }

    public PipeItemStack withCount(int newCount) {
        if (newCount <= 0 || itemId.isEmpty()) {
            return EMPTY;
        }
        return new PipeItemStack(itemId, newCount, maxStackSize, componentHash);
    }
}
