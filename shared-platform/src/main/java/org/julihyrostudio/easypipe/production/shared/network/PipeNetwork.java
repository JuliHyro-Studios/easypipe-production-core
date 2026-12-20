package org.julihyrostudio.easypipe.production.shared.network;

import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.api.policy.AllocationPlan;
import org.julihyrostudio.easypipe.production.api.policy.DistributionPolicy;
import org.julihyrostudio.easypipe.production.api.policy.SinkSnapshot;
import org.julihyrostudio.easypipe.production.api.port.ChunkTicketPort;
import org.julihyrostudio.easypipe.production.api.port.ItemContainerPort;
import org.julihyrostudio.easypipe.production.api.port.McWorldPort;
import org.julihyrostudio.easypipe.production.shared.policy.EvenSplitPolicy;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

public final class PipeNetwork {
    public record PortKey(PipePos pipePos, PipeDir dir) {
    }

    private final Set<PipePos> members = new HashSet<>();
    private final List<TransitBundle> bundles = new ArrayList<>();
    private final Map<PortKey, Integer> reservedCounts = new HashMap<>();
    private final Map<PortKey, Long> exportCooldowns = new HashMap<>();
    private final Map<Long, Integer> chunkTicketRefCounts = new HashMap<>();

    private DistributionPolicy policy = new EvenSplitPolicy();
    private int roundRobinCursor = 0;
    private boolean backpressured = false;
    private boolean shutdown = false;
    private String shutdownReason = "";

    public Set<PipePos> members() {
        return Collections.unmodifiableSet(members);
    }

    public List<TransitBundle> bundles() {
        return Collections.unmodifiableList(bundles);
    }

    public boolean isBackpressured() {
        return backpressured;
    }

    public boolean isShutdown() {
        return shutdown;
    }

    public String shutdownReason() {
        return shutdownReason;
    }

    public boolean setShutdown(boolean shutdown, String reason) {
        String normalized = shutdown && reason != null ? reason : "";
        boolean changed = (this.shutdown != shutdown) || !this.shutdownReason.equals(normalized);
        this.shutdown = shutdown;
        this.shutdownReason = normalized;
        return changed;
    }

    public void setPolicy(DistributionPolicy policy) {
        if (policy != null) {
            this.policy = policy;
        }
    }

    public void rebuildMembers(PipePos origin, McWorldPort world) {
        members.clear();
        if (!world.isPipe(origin)) {
            return;
        }
        Deque<PipePos> queue = new ArrayDeque<>();
        queue.add(origin);
        members.add(origin);

        while (!queue.isEmpty()) {
            PipePos current = queue.poll();
            for (PipeDir dir : PipeDir.values()) {
                if (world.getFaceState(current, dir) != FaceState.PIPE) {
                    continue;
                }
                PipePos next = current.offset(dir);
                if (!members.contains(next) && world.isPipe(next)
                        && world.getFaceState(next, dir.opposite()) == FaceState.PIPE) {
                    members.add(next);
                    queue.add(next);
                }
            }
        }
    }

    public void tick(McWorldPort world, Consumer<PipeSyncEvent> syncSink) {
        if (world.isClientSide() || members.isEmpty() || shutdown) {
            return;
        }
        long tick = world.gameTime();

        // 1. Advance existing bundles
        advanceBundles(world, tick, syncSink);

        // 2. Refresh backpressured state
        boolean anyCirculating = false;
        for (TransitBundle b : bundles) {
            if (b.isCirculating()) {
                anyCirculating = true;
                break;
            }
        }
        if (backpressured && !anyCirculating) {
            backpressured = false;
            syncSink.accept(new PipeSyncEvent(
                    PipeSyncEvent.Type.NETWORK_STATE, null, PipeItemStack.EMPTY, List.of(), 0.0, tick, false, false
            ));
        }

        // 3. Export new bundles if NOT backpressured
        if (!backpressured) {
            processExports(world, tick, syncSink);
        }

        // 4. Sync on-demand chunk tickets
        reconcileChunkTickets(world.chunkTickets());
    }

    private void advanceBundles(McWorldPort world, long tick, Consumer<PipeSyncEvent> syncSink) {
        Iterator<TransitBundle> it = bundles.iterator();
        while (it.hasNext()) {
            TransitBundle bundle = it.next();
            PipeAttributes attrs = world.getPipeAttributes(bundle.currentPipePos());
            double speed = attrs != null ? attrs.blocksPerTick() : 0.10;
            bundle.advance(speed);

            if (!bundle.isAtEnd()) {
                continue;
            }

            if (bundle.isReturning()) {
                handleReturnArrival(world, tick, bundle, it, syncSink);
            } else {
                handleTargetArrival(world, tick, bundle, it, syncSink);
            }
        }
    }

    private void handleTargetArrival(
            McWorldPort world,
            long tick,
            TransitBundle bundle,
            Iterator<TransitBundle> it,
            Consumer<PipeSyncEvent> syncSink
    ) {
        PortKey targetKey = new PortKey(bundle.targetPos(), bundle.targetDir());
        releaseReservation(targetKey, bundle.stack().count());

        PipeItemStack remaining = bundle.stack();
        if (world.isPipe(bundle.targetPos())
                && world.getFaceState(bundle.targetPos(), bundle.targetDir()) == FaceState.IMPORT
                && world.isPortActive(bundle.targetPos(), bundle.targetDir())
                && world.acceptsItem(bundle.targetPos(), bundle.targetDir(), remaining)) {
            PipePos containerPos = bundle.targetPos().offset(bundle.targetDir());
            Optional<ItemContainerPort> optPort = world.resolveContainer(containerPos, bundle.targetDir().opposite());
            if (optPort.isPresent()) {
                remaining = optPort.get().insert(remaining, false);
            }
        }

        if (remaining.isEmpty()) {
            it.remove();
            syncSink.accept(new PipeSyncEvent(
                    PipeSyncEvent.Type.REMOVE, bundle.id(), PipeItemStack.EMPTY, List.of(), 0.0, tick, false, backpressured
            ));
            return;
        }

        bundle.setStack(remaining);

        // Try rerouting to another IMPORT sink with free allocation
        if (tryReroute(world, tick, bundle, bundle.currentPipePos(), targetKey, syncSink)) {
            return;
        }

        // Bounce back toward source
        List<PipePos> backPath = findPath(bundle.currentPipePos(), bundle.sourcePos(), world);
        if (backPath.isEmpty()) {
            bundle.reverseRoute(false, tick);
        } else {
            bundle.rerouteTo(backPath, bundle.sourcePos(), bundle.sourceDir(), tick);
            bundle.reverseRoute(false, tick);
            // rerouteTo already set from current -> source, so keep forward route to source while marking returning
            List<PipePos> toSource = findPath(bundle.currentPipePos(), bundle.sourcePos(), world);
            bundle.rerouteTo(toSource, bundle.sourcePos(), bundle.sourceDir(), tick);
            // mark as returning without double reversing
            markReturning(bundle, false, tick);
        }
        PipeAttributes attrs = world.getPipeAttributes(bundle.currentPipePos());
        syncSink.accept(new PipeSyncEvent(
                PipeSyncEvent.Type.REVERSE, bundle.id(), bundle.stack(), bundle.route(),
                attrs != null ? attrs.blocksPerTick() : 0.10, tick, true, backpressured
        ));
    }

    private void markReturning(TransitBundle bundle, boolean circulating, long tick) {
        List<PipePos> cur = new ArrayList<>(bundle.route());
        Collections.reverse(cur);
        // reverseRoute flips route, so flipping before calling restores exact forward-to-source path
        bundle.rerouteTo(cur, bundle.targetPos(), bundle.targetDir(), tick);
        bundle.reverseRoute(circulating, tick);
    }

    private void handleReturnArrival(
            McWorldPort world,
            long tick,
            TransitBundle bundle,
            Iterator<TransitBundle> it,
            Consumer<PipeSyncEvent> syncSink
    ) {
        PipeItemStack remaining = bundle.stack();

        // First try inserting into ANY available IMPORT sink (in case one opened up)
        if (tryReroute(world, tick, bundle, bundle.currentPipePos(), null, syncSink)) {
            return;
        }

        // Otherwise try returning back into source container
        if (world.isPipe(bundle.sourcePos())) {
            PipePos srcContainer = bundle.sourcePos().offset(bundle.sourceDir());
            Optional<ItemContainerPort> optSrc = world.resolveContainer(srcContainer, bundle.sourceDir().opposite());
            if (optSrc.isPresent()) {
                remaining = optSrc.get().insert(remaining, false);
            }
        }

        if (remaining.isEmpty()) {
            it.remove();
            syncSink.accept(new PipeSyncEvent(
                    PipeSyncEvent.Type.REMOVE, bundle.id(), PipeItemStack.EMPTY, List.of(), 0.0, tick, false, backpressured
            ));
            return;
        }

        // Neither any IMPORT sink nor source can accept: Mekanism-style BACKPRESSURED + circulate!
        bundle.setStack(remaining);
        if (!backpressured) {
            backpressured = true;
            syncSink.accept(new PipeSyncEvent(
                    PipeSyncEvent.Type.NETWORK_STATE, null, PipeItemStack.EMPTY, List.of(), 0.0, tick, false, true
            ));
        }

        bundle.reverseRoute(true, tick);
        PipeAttributes attrs = world.getPipeAttributes(bundle.currentPipePos());
        syncSink.accept(new PipeSyncEvent(
                PipeSyncEvent.Type.REVERSE, bundle.id(), bundle.stack(), bundle.route(),
                attrs != null ? attrs.blocksPerTick() : 0.10, tick, true, true
        ));
    }

    private boolean tryReroute(
            McWorldPort world,
            long tick,
            TransitBundle bundle,
            PipePos fromPipe,
            PortKey excludeSink,
            Consumer<PipeSyncEvent> syncSink
    ) {
        List<SinkSnapshot> candidates = collectSinks(fromPipe, bundle.stack(), world, excludeSink, null);
        if (candidates.isEmpty()) {
            return false;
        }
        List<AllocationPlan> plans = policy.allocate(bundle.stack().count(), candidates, roundRobinCursor);
        if (plans.isEmpty()) {
            return false;
        }
        AllocationPlan chosen = plans.get(0);
        List<PipePos> newPath = findPath(fromPipe, chosen.sinkPipePos(), world);
        if (newPath.isEmpty()) {
            return false;
        }
        roundRobinCursor++;
        reserve(new PortKey(chosen.sinkPipePos(), chosen.sinkDir()), bundle.stack().count());
        bundle.rerouteTo(newPath, chosen.sinkPipePos(), chosen.sinkDir(), tick);
        PipeAttributes attrs = world.getPipeAttributes(fromPipe);
        syncSink.accept(new PipeSyncEvent(
                PipeSyncEvent.Type.REROUTE, bundle.id(), bundle.stack(), newPath,
                attrs != null ? attrs.blocksPerTick() : 0.10, tick, false, backpressured
        ));
        return true;
    }

    private void processExports(McWorldPort world, long tick, Consumer<PipeSyncEvent> syncSink) {
        Map<PipePos, Map<PipePos, Integer>> distCache = new HashMap<>();
        for (PipePos pipePos : members) {
            if (!world.isPipe(pipePos)) {
                continue;
            }
            PipeAttributes pipeAttrs = world.getPipeAttributes(pipePos);
            for (PipeDir dir : PipeDir.values()) {
                if (world.getFaceState(pipePos, dir) != FaceState.EXPORT) {
                    continue;
                }
                if (!world.isPortActive(pipePos, dir)) {
                    continue;
                }
                PortKey exportKey = new PortKey(pipePos, dir);
                PortAttributes portAttrs = world.getPortAttributes(pipePos, dir);
                long lastExport = exportCooldowns.getOrDefault(exportKey, Long.MIN_VALUE / 2);
                if (tick - lastExport < portAttrs.transferIntervalTicks()) {
                    continue;
                }

                PipePos containerPos = pipePos.offset(dir);
                Optional<ItemContainerPort> optSrc = world.resolveContainer(containerPos, dir.opposite());
                if (optSrc.isEmpty()) {
                    continue;
                }
                ItemContainerPort src = optSrc.get();
                int batchLimit = Math.min(portAttrs.maxTransferCount(), pipeAttrs.maxBundleSize());
                PipeItemStack peek = src.extractMatching(batchLimit, true, s -> world.acceptsItem(pipePos, dir, s));
                if (peek.isEmpty()) {
                    continue;
                }

                List<SinkSnapshot> sinks = collectSinks(pipePos, peek, world, null, distCache);
                if (sinks.isEmpty()) {
                    continue;
                }

                List<AllocationPlan> plans = policy.allocate(peek.count(), sinks, roundRobinCursor);
                if (plans.isEmpty()) {
                    continue;
                }

                int totalPlanned = 0;
                for (AllocationPlan plan : plans) {
                    totalPlanned += plan.amount();
                }
                PipeItemStack extracted = src.extractMatching(totalPlanned, false, s -> s.itemId().equals(peek.itemId()) && world.acceptsItem(pipePos, dir, s));
                if (extracted.isEmpty()) {
                    continue;
                }

                exportCooldowns.put(exportKey, tick);
                roundRobinCursor++;

                int leftToSend = extracted.count();
                for (AllocationPlan plan : plans) {
                    if (leftToSend <= 0) {
                        break;
                    }
                    int sendAmt = Math.min(plan.amount(), leftToSend);
                    leftToSend -= sendAmt;

                    List<PipePos> path = findPath(pipePos, plan.sinkPipePos(), world);
                    if (path.isEmpty()) {
                        world.dropItem(pipePos, extracted.withCount(sendAmt));
                        continue;
                    }

                    PortKey sinkKey = new PortKey(plan.sinkPipePos(), plan.sinkDir());
                    reserve(sinkKey, sendAmt);

                    PipeItemStack chunkStack = extracted.withCount(sendAmt);
                    TransitBundle bundle = new TransitBundle(
                            UUID.randomUUID(), chunkStack, path,
                            pipePos, dir, plan.sinkPipePos(), plan.sinkDir(), tick
                    );
                    bundles.add(bundle);
                    syncSink.accept(new PipeSyncEvent(
                            PipeSyncEvent.Type.LAUNCH, bundle.id(), chunkStack, path,
                            pipeAttrs.blocksPerTick(), tick, false, false
                    ));
                }
            }
        }
    }

    private List<SinkSnapshot> collectSinks(
            PipePos origin, PipeItemStack sample, McWorldPort world, PortKey exclude,
            Map<PipePos, Map<PipePos, Integer>> distCache
    ) {
        List<SinkSnapshot> result = new ArrayList<>();
        Map<PipePos, Integer> distances = distCache != null
                ? distCache.computeIfAbsent(origin, k -> bfsDistances(k, world))
                : bfsDistances(origin, world);

        for (Map.Entry<PipePos, Integer> entry : distances.entrySet()) {
            PipePos pos = entry.getKey();
            int dist = entry.getValue();
            if (!world.isPipe(pos)) {
                continue;
            }
            for (PipeDir dir : PipeDir.values()) {
                if (world.getFaceState(pos, dir) != FaceState.IMPORT) {
                    continue;
                }
                if (!world.isPortActive(pos, dir) || !world.acceptsItem(pos, dir, sample)) {
                    continue;
                }
                PortKey key = new PortKey(pos, dir);
                if (key.equals(exclude)) {
                    continue;
                }
                PipePos containerPos = pos.offset(dir);
                Optional<ItemContainerPort> optPort = world.resolveContainer(containerPos, dir.opposite());
                if (optPort.isEmpty()) {
                    continue;
                }
                int rawCap = optPort.get().remainingCapacity(sample);
                int reserved = reservedCounts.getOrDefault(key, 0);
                int available = Math.max(0, rawCap - reserved);
                if (available > 0) {
                    PortAttributes portAttrs = world.getPortAttributes(pos, dir);
                    result.add(new SinkSnapshot(pos, dir, portAttrs.priority(), dist, available));
                }
            }
        }
        return result;
    }

    private Map<PipePos, Integer> bfsDistances(PipePos start, McWorldPort world) {
        Map<PipePos, Integer> dist = new HashMap<>();
        Deque<PipePos> queue = new ArrayDeque<>();
        dist.put(start, 0);
        queue.add(start);

        while (!queue.isEmpty()) {
            PipePos cur = queue.poll();
            int curDist = dist.get(cur);
            for (PipeDir dir : PipeDir.values()) {
                if (world.getFaceState(cur, dir) != FaceState.PIPE) {
                    continue;
                }
                PipePos next = cur.offset(dir);
                if (!dist.containsKey(next) && world.isPipe(next)
                        && world.getFaceState(next, dir.opposite()) == FaceState.PIPE) {
                    dist.put(next, curDist + 1);
                    queue.add(next);
                }
            }
        }
        return dist;
    }

    public List<PipePos> findPath(PipePos start, PipePos goal, McWorldPort world) {
        if (start.equals(goal)) {
            return List.of(start);
        }
        Map<PipePos, PipePos> parent = new HashMap<>();
        Deque<PipePos> queue = new ArrayDeque<>();
        queue.add(start);
        parent.put(start, start);

        while (!queue.isEmpty()) {
            PipePos cur = queue.poll();
            for (PipeDir dir : PipeDir.values()) {
                if (world.getFaceState(cur, dir) != FaceState.PIPE) {
                    continue;
                }
                PipePos next = cur.offset(dir);
                if (!parent.containsKey(next) && world.isPipe(next)
                        && world.getFaceState(next, dir.opposite()) == FaceState.PIPE) {
                    parent.put(next, cur);
                    if (next.equals(goal)) {
                        List<PipePos> path = new ArrayList<>();
                        PipePos step = goal;
                        while (!step.equals(start)) {
                            path.add(step);
                            step = parent.get(step);
                        }
                        path.add(start);
                        Collections.reverse(path);
                        return path;
                    }
                    queue.add(next);
                }
            }
        }
        return List.of();
    }

    public List<PipeItemStack> dropBundlesAt(PipePos brokenPos, Consumer<PipeSyncEvent> syncSink, long tick) {
        List<PipeItemStack> dropped = new ArrayList<>();
        Iterator<TransitBundle> it = bundles.iterator();
        while (it.hasNext()) {
            TransitBundle b = it.next();
            if (b.currentPipePos().equals(brokenPos)) {
                if (!b.isReturning()) {
                    releaseReservation(new PortKey(b.targetPos(), b.targetDir()), b.stack().count());
                }
                dropped.add(b.stack());
                it.remove();
                syncSink.accept(new PipeSyncEvent(
                        PipeSyncEvent.Type.REMOVE, b.id(), PipeItemStack.EMPTY, List.of(), 0.0, tick, false, backpressured
                ));
            }
        }
        return dropped;
    }

    private void reconcileChunkTickets(ChunkTicketPort tickets) {
        Set<Long> needed = new HashSet<>();
        for (TransitBundle b : bundles) {
            for (PipePos p : b.route()) {
                needed.add(p.chunkKey());
            }
        }

        // Acquire new needed chunks
        for (long key : needed) {
            if (!chunkTicketRefCounts.containsKey(key)) {
                chunkTicketRefCounts.put(key, 1);
                int cx = (int) (key >> 32);
                int cz = (int) key;
                tickets.acquire(cx, cz);
            }
        }

        // Release chunks no longer carrying any bundle
        Iterator<Map.Entry<Long, Integer>> it = chunkTicketRefCounts.entrySet().iterator();
        while (it.hasNext()) {
            long key = it.next().getKey();
            if (!needed.contains(key)) {
                it.remove();
                int cx = (int) (key >> 32);
                int cz = (int) key;
                tickets.release(cx, cz);
            }
        }
    }

    public NetworkStats computeStats(McWorldPort world) {
        int exports = 0;
        int imports = 0;
        int disabled = 0;
        int pipeUpgrades = 0;
        int busUpgrades = 0;
        double sumSpeed = 0.0;
        double maxSpeed = 0.0;
        int countedPipes = 0;

        for (PipePos pos : members) {
            if (!world.isPipe(pos)) {
                continue;
            }
            countedPipes++;
            PipeAttributes pAttr = world.getPipeAttributes(pos);
            if (pAttr != null) {
                pipeUpgrades += Math.max(0, pAttr.level() - 1);
                sumSpeed += pAttr.blocksPerTick();
                if (pAttr.blocksPerTick() > maxSpeed) {
                    maxSpeed = pAttr.blocksPerTick();
                }
            }
            for (PipeDir dir : PipeDir.values()) {
                FaceState st = world.getFaceState(pos, dir);
                if (st == FaceState.EXPORT) {
                    exports++;
                } else if (st == FaceState.IMPORT) {
                    imports++;
                } else if (st == FaceState.DISABLED) {
                    disabled++;
                }
                if (st.isContainerBus()) {
                    PortAttributes portAttr = world.getPortAttributes(pos, dir);
                    if (portAttr != null) {
                        busUpgrades += Math.max(0, portAttr.level() - 1);
                    }
                }
            }
        }

        double avgSpeed = countedPipes > 0 ? (sumSpeed / countedPipes) : 0.0;
        return new NetworkStats(
                countedPipes, exports, imports, disabled,
                bundles.size(), backpressured,
                pipeUpgrades, busUpgrades, avgSpeed, maxSpeed
        );
    }

    public void releaseAllTickets(ChunkTicketPort tickets) {
        for (long key : chunkTicketRefCounts.keySet()) {
            tickets.release((int) (key >> 32), (int) key);
        }
        chunkTicketRefCounts.clear();
    }

    private void reserve(PortKey key, int amount) {
        if (amount > 0) {
            reservedCounts.merge(key, amount, Integer::sum);
        }
    }

    private void releaseReservation(PortKey key, int amount) {
        reservedCounts.computeIfPresent(key, (k, v) -> (v - amount) <= 0 ? null : (v - amount));
    }
}
