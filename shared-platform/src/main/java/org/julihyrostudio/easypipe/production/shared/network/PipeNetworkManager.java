package org.julihyrostudio.easypipe.production.shared.network;

import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.api.port.McWorldPort;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public final class PipeNetworkManager {
    private final Map<String, List<PipeNetwork>> worldNetworks = new HashMap<>();

    public void markDirty(String worldKey, PipePos pos, McWorldPort world) {
        List<PipeNetwork> nets = worldNetworks.computeIfAbsent(worldKey, k -> new ArrayList<>());
        PipeNetwork target = null;
        for (PipeNetwork net : nets) {
            if (net.members().contains(pos)) {
                target = net;
                break;
            }
        }
        if (target == null) {
            target = new PipeNetwork();
            nets.add(target);
        }
        target.rebuildMembers(pos, world);
        // Any topology or bus-mode edit unfreezes a stale SHUTDOWN so changes take effect immediately
        if (target.isShutdown()) {
            target.setShutdown(false, "");
        }
        if (target.members().isEmpty()) {
            target.releaseAllTickets(world.chunkTickets());
            nets.remove(target);
        }
        deduplicateNetworks(nets, world);
    }

    public List<PipeItemStack> onPipeBroken(String worldKey, PipePos pos, McWorldPort world, Consumer<PipeSyncEvent> syncSink) {
        List<PipeItemStack> dropped = new ArrayList<>();
        List<PipeNetwork> nets = worldNetworks.get(worldKey);
        if (nets == null) {
            return dropped;
        }
        for (PipeNetwork net : new ArrayList<>(nets)) {
            if (net.members().contains(pos)) {
                dropped.addAll(net.dropBundlesAt(pos, syncSink, world.gameTime()));
            }
        }
        return dropped;
    }

    public void tickWorld(String worldKey, McWorldPort world, Consumer<PipeSyncEvent> syncSink) {
        List<PipeNetwork> nets = worldNetworks.get(worldKey);
        if (nets == null || nets.isEmpty()) {
            return;
        }
        for (PipeNetwork net : new ArrayList<>(nets)) {
            net.tick(world, syncSink);
        }
    }

    public NetworkStats inspectNetwork(String worldKey, PipePos pos, McWorldPort world) {
        List<PipeNetwork> nets = worldNetworks.get(worldKey);
        if (nets != null) {
            for (PipeNetwork net : nets) {
                if (net.members().contains(pos)) {
                    return net.computeStats(world);
                }
            }
        }
        PipeNetwork temp = new PipeNetwork();
        temp.rebuildMembers(pos, world);
        return temp.computeStats(world);
    }

    public Set<PipePos> getNetworkMembers(String worldKey, PipePos pos, McWorldPort world) {
        List<PipeNetwork> nets = worldNetworks.get(worldKey);
        if (nets != null) {
            for (PipeNetwork net : nets) {
                if (net.members().contains(pos)) {
                    return net.members();
                }
            }
        }
        PipeNetwork temp = new PipeNetwork();
        temp.rebuildMembers(pos, world);
        return temp.members();
    }

    /**
     * Freezes or resumes the entire pipe network containing {@code pos}.
     * Returns true if the shutdown state actually transitioned.
     */
    public boolean setNetworkShutdown(String worldKey, PipePos pos, McWorldPort world, boolean shutdown, String reason) {
        List<PipeNetwork> nets = worldNetworks.get(worldKey);
        if (nets != null) {
            for (PipeNetwork net : nets) {
                if (net.members().contains(pos)) {
                    return net.setShutdown(shutdown, reason);
                }
            }
        }
        return false;
    }

    public boolean isNetworkShutdown(String worldKey, PipePos pos) {
        List<PipeNetwork> nets = worldNetworks.get(worldKey);
        if (nets != null) {
            for (PipeNetwork net : nets) {
                if (net.members().contains(pos)) {
                    return net.isShutdown();
                }
            }
        }
        return false;
    }

    public void clearWorld(String worldKey, McWorldPort world) {
        List<PipeNetwork> nets = worldNetworks.remove(worldKey);
        if (nets != null) {
            for (PipeNetwork net : nets) {
                net.releaseAllTickets(world.chunkTickets());
            }
        }
    }

    private void deduplicateNetworks(List<PipeNetwork> nets, McWorldPort world) {
        Set<PipePos> seen = new HashSet<>();
        List<PipeNetwork> kept = new ArrayList<>();
        for (PipeNetwork net : nets) {
            boolean overlaps = false;
            for (PipePos p : net.members()) {
                if (seen.contains(p)) {
                    overlaps = true;
                    break;
                }
            }
            if (!overlaps && !net.members().isEmpty()) {
                seen.addAll(net.members());
                kept.add(net);
            } else {
                net.releaseAllTickets(world.chunkTickets());
            }
        }
        nets.clear();
        nets.addAll(kept);
    }
}
