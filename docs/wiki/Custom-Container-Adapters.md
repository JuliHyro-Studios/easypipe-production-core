# Custom Container Adapters

By default, EasyPipe talks to vanilla `Container` / `WorldlyContainer` blocks through `VanillaContainerAdapter` (priority `-10`). To expose a custom inventory system (for example, a deep storage crate, drawer bank, or mod-specific tank/buffer), implement `ContainerPortAdapter` and `ItemContainerPort`.

Higher `priority()` values are checked first.

## Complete example

```java
package com.example.myaddon;

import org.julihyrostudio.easypipe.production.api.EasyPipeApi;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.api.port.ContainerPortAdapter;
import org.julihyrostudio.easypipe.production.api.port.ItemContainerPort;

import java.util.Optional;
import java.util.function.Predicate;

public final class ExampleDrawerAdapter implements ContainerPortAdapter {
    @Override
    public int priority() {
        // Checked before VanillaContainerAdapter (-10)
        return 10;
    }

    @Override
    public Optional<ItemContainerPort> resolve(Object worldContext, PipePos containerPos, PipeDir accessFace) {
        // Check worldContext (e.g. net.minecraft.world.level.Level) for your block entity at containerPos.
        // Return Optional.empty() when the block is not handled by your adapter.
        return Optional.empty();
    }

    public static void register() {
        EasyPipeApi.registerContainerAdapter(new ExampleDrawerAdapter());
    }

    // Minimal ItemContainerPort contract showing extractMatching support for Filter Cards
    public static final class DrawerPort implements ItemContainerPort {
        private PipeItemStack stored = PipeItemStack.EMPTY;

        @Override
        public int slotCount() {
            return 1;
        }

        @Override
        public PipeItemStack getStack(int slotIndex) {
            return slotIndex == 0 ? stored : PipeItemStack.EMPTY;
        }

        @Override
        public boolean canInsert(PipeItemStack stack) {
            return remainingCapacity(stack) > 0;
        }

        @Override
        public int remainingCapacity(PipeItemStack stack) {
            if (stack == null || stack.isEmpty()) {
                return 0;
            }
            if (stored.isEmpty()) {
                return stack.maxStackSize();
            }
            if (stored.matchesItem(stack)) {
                return Math.max(0, stored.maxStackSize() - stored.count());
            }
            return 0;
        }

        @Override
        public PipeItemStack insert(PipeItemStack stack, boolean simulate) {
            if (stack == null || stack.isEmpty()) {
                return PipeItemStack.EMPTY;
            }
            int room = remainingCapacity(stack);
            int moved = Math.min(room, stack.count());
            if (!simulate && moved > 0) {
                stored = stored.isEmpty()
                        ? stack.withCount(moved)
                        : stored.withCount(stored.count() + moved);
            }
            return stack.withCount(stack.count() - moved);
        }

        @Override
        public PipeItemStack extract(int maxAmount, boolean simulate) {
            return extractMatching(maxAmount, simulate, null);
        }

        @Override
        public PipeItemStack extractMatching(int maxAmount, boolean simulate, Predicate<PipeItemStack> filter) {
            if (maxAmount <= 0 || stored.isEmpty()) {
                return PipeItemStack.EMPTY;
            }
            int moved = Math.min(maxAmount, stored.count());
            PipeItemStack candidate = stored.withCount(moved);
            if (filter != null && !filter.test(candidate)) {
                return PipeItemStack.EMPTY;
            }
            if (!simulate) {
                int left = stored.count() - moved;
                stored = left <= 0 ? PipeItemStack.EMPTY : stored.withCount(left);
            }
            return candidate;
        }
    }
}
```

## Notes

- Always implement `extractMatching(...)` if your container has multiple slots, otherwise filtered exports can stall behind a non-matching item in slot 0.
- Respect `simulate == true` strictly: never mutate inventory state during simulation calls.
- Return `Optional.empty()` quickly for unrelated blocks so lookup overhead stays low.
