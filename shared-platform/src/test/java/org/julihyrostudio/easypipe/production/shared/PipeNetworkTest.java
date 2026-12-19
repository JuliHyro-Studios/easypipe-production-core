package org.julihyrostudio.easypipe.production.shared;

import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.api.model.PipeTier;
import org.julihyrostudio.easypipe.production.api.port.ChunkTicketPort;
import org.julihyrostudio.easypipe.production.api.port.ItemContainerPort;
import org.julihyrostudio.easypipe.production.api.port.McWorldPort;
import org.julihyrostudio.easypipe.production.shared.network.PipeNetwork;
import org.julihyrostudio.easypipe.production.shared.network.PipeSyncEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PipeNetworkTest {
    static final class FakeContainer implements ItemContainerPort {
        PipeItemStack stack;
        final int capacity;

        FakeContainer(PipeItemStack initial, int capacity) {
            this.stack = initial;
            this.capacity = capacity;
        }

        @Override
        public int slotCount() {
            return 1;
        }

        @Override
        public PipeItemStack getStack(int slot) {
            return stack;
        }

        @Override
        public boolean canInsert(PipeItemStack in) {
            return remainingCapacity(in) > 0;
        }

        @Override
        public int remainingCapacity(PipeItemStack in) {
            if (stack.isEmpty()) {
                return capacity;
            }
            if (stack.matchesItem(in)) {
                return Math.max(0, capacity - stack.count());
            }
            return 0;
        }

        @Override
        public PipeItemStack insert(PipeItemStack in, boolean simulate) {
            int room = remainingCapacity(in);
            int move = Math.min(room, in.count());
            if (!simulate && move > 0) {
                stack = stack.isEmpty() ? in.withCount(move) : stack.withCount(stack.count() + move);
            }
            return in.withCount(in.count() - move);
        }

        @Override
        public PipeItemStack extract(int maxAmount, boolean simulate) {
            if (stack.isEmpty()) {
                return PipeItemStack.EMPTY;
            }
            int move = Math.min(maxAmount, stack.count());
            PipeItemStack out = stack.withCount(move);
            if (!simulate) {
                stack = stack.withCount(stack.count() - move);
            }
            return out;
        }
    }

    static final class FakeWorld implements McWorldPort {
        long time = 0;
        final Map<PipePos, Map<PipeDir, FaceState>> pipes = new HashMap<>();
        final Map<PipePos, FakeContainer> containers = new HashMap<>();
        final Set<Long> forcedChunks = new HashSet<>();
        final PipeAttributes attrs = PipeTier.DIAMOND.pipeAttributes(); // 0.80 b/t for snappy test
        final PortAttributes portAttrs = new PortAttributes(1, 1, 64, 0);

        final ChunkTicketPort tickets = new ChunkTicketPort() {
            @Override
            public void acquire(int cx, int cz) {
                forcedChunks.add((((long) cx) << 32) ^ (cz & 0xffffffffL));
            }

            @Override
            public void release(int cx, int cz) {
                forcedChunks.remove((((long) cx) << 32) ^ (cz & 0xffffffffL));
            }
        };

        void addPipe(PipePos pos) {
            pipes.computeIfAbsent(pos, k -> new EnumMap<>(PipeDir.class));
        }

        void setFace(PipePos pos, PipeDir dir, FaceState state) {
            addPipe(pos);
            pipes.get(pos).put(dir, state);
        }

        @Override
        public long gameTime() {
            return time;
        }

        @Override
        public boolean isClientSide() {
            return false;
        }

        @Override
        public boolean isLoaded(PipePos pos) {
            return true;
        }

        @Override
        public boolean isPipe(PipePos pos) {
            return pipes.containsKey(pos);
        }

        @Override
        public PipeAttributes getPipeAttributes(PipePos pos) {
            return attrs;
        }

        @Override
        public FaceState getFaceState(PipePos pos, PipeDir dir) {
            return pipes.getOrDefault(pos, Map.of()).getOrDefault(dir, FaceState.NONE);
        }

        @Override
        public PortAttributes getPortAttributes(PipePos pos, PipeDir dir) {
            return portAttrs;
        }

        @Override
        public Optional<ItemContainerPort> resolveContainer(PipePos containerPos, PipeDir accessFace) {
            return Optional.ofNullable(containers.get(containerPos));
        }

        @Override
        public void dropItem(PipePos pos, PipeItemStack stack) {
        }

        @Override
        public ChunkTicketPort chunkTickets() {
            return tickets;
        }
    }

    @Test
    void deliversItemAndReleasesOnDemandChunkTickets() {
        FakeWorld world = new FakeWorld();
        PipePos p0 = new PipePos(0, 0, 0);
        PipePos p1 = new PipePos(1, 0, 0);
        world.setFace(p0, PipeDir.WEST, FaceState.EXPORT);
        world.setFace(p0, PipeDir.EAST, FaceState.PIPE);
        world.setFace(p1, PipeDir.WEST, FaceState.PIPE);
        world.setFace(p1, PipeDir.EAST, FaceState.IMPORT);

        FakeContainer src = new FakeContainer(new PipeItemStack("minecraft:iron_ingot", 8, 64, 0), 64);
        FakeContainer dst = new FakeContainer(PipeItemStack.EMPTY, 64);
        world.containers.put(p0.offset(PipeDir.WEST), src);
        world.containers.put(p1.offset(PipeDir.EAST), dst);

        PipeNetwork net = new PipeNetwork();
        net.rebuildMembers(p0, world);

        List<PipeSyncEvent> events = new ArrayList<>();
        // Tick 0: exports bundle and acquires chunk ticket
        net.tick(world, events::add);
        assertFalse(net.bundles().isEmpty());
        assertFalse(world.forcedChunks.isEmpty());

        // Advance until delivered
        for (int i = 0; i < 10; i++) {
            world.time++;
            net.tick(world, events::add);
        }

        assertEquals(0, src.stack.count());
        assertEquals(8, dst.stack.count());
        assertTrue(net.bundles().isEmpty());
        assertTrue(world.forcedChunks.isEmpty());
    }

    @Test
    void entersBackpressureAndResumesWhenSlotOpens() {
        FakeWorld world = new FakeWorld();
        PipePos p0 = new PipePos(0, 0, 0);
        PipePos p1 = new PipePos(1, 0, 0);
        world.setFace(p0, PipeDir.WEST, FaceState.EXPORT);
        world.setFace(p0, PipeDir.EAST, FaceState.PIPE);
        world.setFace(p1, PipeDir.WEST, FaceState.PIPE);
        world.setFace(p1, PipeDir.EAST, FaceState.IMPORT);

        FakeContainer src = new FakeContainer(new PipeItemStack("minecraft:diamond", 10, 64, 0), 10);
        FakeContainer dst = new FakeContainer(PipeItemStack.EMPTY, 10);
        world.containers.put(p0.offset(PipeDir.WEST), src);
        world.containers.put(p1.offset(PipeDir.EAST), dst);

        PipeNetwork net = new PipeNetwork();
        net.rebuildMembers(p0, world);
        List<PipeSyncEvent> events = new ArrayList<>();

        // Launch bundle of 10 diamonds
        net.tick(world, events::add);
        assertEquals(1, net.bundles().size());

        // Fill BOTH destination and source mid-transit!
        dst.stack = new PipeItemStack("minecraft:cobblestone", 10, 64, 0);
        src.stack = new PipeItemStack("minecraft:cobblestone", 10, 64, 0);

        for (int i = 0; i < 12; i++) {
            world.time++;
            net.tick(world, events::add);
        }

        // Network MUST enter BACKPRESSURED and keep the 10 diamonds circulating safely
        assertTrue(net.isBackpressured());
        assertEquals(1, net.bundles().size());
        assertEquals(10, net.bundles().get(0).stack().count());

        // Now free up destination chest
        dst.stack = PipeItemStack.EMPTY;
        for (int i = 0; i < 12; i++) {
            world.time++;
            net.tick(world, events::add);
        }

        assertFalse(net.isBackpressured());
        assertTrue(net.bundles().isEmpty());
        assertEquals("minecraft:diamond", dst.stack.itemId());
        assertEquals(10, dst.stack.count());
    }
}
