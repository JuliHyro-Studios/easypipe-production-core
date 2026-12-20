package org.julihyrostudio.easypipe.production.mc1211;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.api.port.ContainerPortAdapter;
import org.julihyrostudio.easypipe.production.api.port.ItemContainerPort;

import java.util.Optional;
import java.util.function.Predicate;

public final class VanillaContainerAdapter implements ContainerPortAdapter {
    @Override
    public int priority() {
        return -10;
    }

    @Override
    public Optional<ItemContainerPort> resolve(Object worldContext, PipePos containerPos, PipeDir accessFace) {
        if (!(worldContext instanceof Level level)) {
            return Optional.empty();
        }
        BlockPos pos = Mc1211Converters.toMcPos(containerPos);
        if (!level.isLoaded(pos)) {
            return Optional.empty();
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof Container container) {
            Direction side = Mc1211Converters.toMcDir(accessFace);
            return Optional.of(new WrappedContainer(container, side));
        }
        return Optional.empty();
    }

    private static final class WrappedContainer implements ItemContainerPort {
        private final Container container;
        private final Direction side;

        private WrappedContainer(Container container, Direction side) {
            this.container = container;
            this.side = side;
        }

        private int[] accessibleSlots() {
            if (container instanceof WorldlyContainer worldly) {
                return worldly.getSlotsForFace(side);
            }
            int[] slots = new int[container.getContainerSize()];
            for (int i = 0; i < slots.length; i++) {
                slots[i] = i;
            }
            return slots;
        }

        private boolean canPlace(int slot, ItemStack stack) {
            if (!container.canPlaceItem(slot, stack)) {
                return false;
            }
            if (container instanceof WorldlyContainer worldly) {
                return worldly.canPlaceItemThroughFace(slot, stack, side);
            }
            return true;
        }

        private boolean canTake(int slot, ItemStack stack) {
            if (container instanceof WorldlyContainer worldly) {
                return worldly.canTakeItemThroughFace(slot, stack, side);
            }
            return true;
        }

        @Override
        public int slotCount() {
            return accessibleSlots().length;
        }

        @Override
        public PipeItemStack getStack(int slotIndex) {
            int[] slots = accessibleSlots();
            if (slotIndex < 0 || slotIndex >= slots.length) {
                return PipeItemStack.EMPTY;
            }
            return Mc1211Converters.toPipeStack(container.getItem(slots[slotIndex]));
        }

        @Override
        public boolean canInsert(PipeItemStack stack) {
            return remainingCapacity(stack) > 0;
        }

        @Override
        public int remainingCapacity(PipeItemStack stack) {
            ItemStack probe = Mc1211Converters.toMcStack(stack);
            if (probe.isEmpty()) {
                return 0;
            }
            int totalRoom = 0;
            for (int slot : accessibleSlots()) {
                if (!canPlace(slot, probe)) {
                    continue;
                }
                ItemStack existing = container.getItem(slot);
                int max = Math.min(probe.getMaxStackSize(), container.getMaxStackSize());
                if (existing.isEmpty()) {
                    totalRoom += max;
                } else if (ItemStack.isSameItemSameComponents(existing, probe)) {
                    totalRoom += Math.max(0, max - existing.getCount());
                }
            }
            return totalRoom;
        }

        @Override
        public PipeItemStack insert(PipeItemStack stack, boolean simulate) {
            ItemStack toInsert = Mc1211Converters.toMcStack(stack);
            if (toInsert.isEmpty()) {
                return PipeItemStack.EMPTY;
            }
            int remaining = stack.count();
            for (int slot : accessibleSlots()) {
                if (remaining <= 0) {
                    break;
                }
                if (!canPlace(slot, toInsert)) {
                    continue;
                }
                ItemStack existing = container.getItem(slot);
                int max = Math.min(toInsert.getMaxStackSize(), container.getMaxStackSize());
                if (existing.isEmpty()) {
                    int move = Math.min(remaining, max);
                    if (!simulate) {
                        ItemStack placed = toInsert.copy();
                        placed.setCount(move);
                        container.setItem(slot, placed);
                        container.setChanged();
                    }
                    remaining -= move;
                } else if (ItemStack.isSameItemSameComponents(existing, toInsert)) {
                    int space = Math.max(0, max - existing.getCount());
                    int move = Math.min(remaining, space);
                    if (move > 0) {
                        if (!simulate) {
                            existing.grow(move);
                            container.setChanged();
                        }
                        remaining -= move;
                    }
                }
            }
            return stack.withCount(remaining);
        }

        @Override
        public PipeItemStack extract(int maxAmount, boolean simulate) {
            return extractMatching(maxAmount, simulate, null);
        }

        @Override
        public PipeItemStack extractMatching(int maxAmount, boolean simulate, Predicate<PipeItemStack> filter) {
            if (maxAmount <= 0) {
                return PipeItemStack.EMPTY;
            }
            for (int slot : accessibleSlots()) {
                ItemStack existing = container.getItem(slot);
                if (existing.isEmpty() || !canTake(slot, existing)) {
                    continue;
                }
                int move = Math.min(maxAmount, existing.getCount());
                PipeItemStack result = Mc1211Converters.toPipeStack(existing).withCount(move);
                if (filter != null && !filter.test(result)) {
                    continue;
                }
                if (!simulate) {
                    container.removeItem(slot, move);
                    container.setChanged();
                }
                return result;
            }
            return PipeItemStack.EMPTY;
        }
    }
}
