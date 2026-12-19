package org.julihyrostudio.easypipe.production.neoforge.client;

import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.neoforge.network.ModNetwork;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientBundleTracker {
    public record RenderBundle(
            UUID id,
            String itemId,
            int count,
            List<PipePos> route,
            double blocksPerTick,
            long startTick,
            boolean returning
    ) {
        public double[] interpolate(long gameTime, float partialTick) {
            if (route.isEmpty()) {
                return new double[]{0.5, 0.5, 0.5};
            }
            if (route.size() == 1) {
                PipePos p = route.get(0);
                return new double[]{p.x() + 0.5, p.y() + 0.5, p.z() + 0.5};
            }
            double elapsed = Math.max(0.0, (gameTime - startTick) + partialTick);
            double totalProgress = elapsed * blocksPerTick;
            int seg = (int) Math.floor(totalProgress);
            if (seg >= route.size() - 1) {
                PipePos last = route.get(route.size() - 1);
                return new double[]{last.x() + 0.5, last.y() + 0.5, last.z() + 0.5};
            }
            double t = totalProgress - seg;
            PipePos a = route.get(seg);
            PipePos b = route.get(seg + 1);
            return new double[]{
                    a.x() + 0.5 + (b.x() - a.x()) * t,
                    a.y() + 0.5 + (b.y() - a.y()) * t,
                    a.z() + 0.5 + (b.z() - a.z()) * t
            };
        }
    }

    private static final Map<UUID, RenderBundle> ACTIVE = new ConcurrentHashMap<>();

    private ClientBundleTracker() {
    }

    public static void apply(ModNetwork.BundleSyncPayload payload) {
        switch (payload.eventType()) {
            case "LAUNCH", "REROUTE", "REVERSE" -> {
                if (payload.bundleId() != null) {
                    ACTIVE.put(payload.bundleId(), new RenderBundle(
                            payload.bundleId(), payload.itemId(), payload.count(),
                            payload.route(), payload.blocksPerTick(), payload.startTick(), payload.returning()
                    ));
                }
            }
            case "REMOVE" -> {
                if (payload.bundleId() != null) {
                    ACTIVE.remove(payload.bundleId());
                }
            }
            default -> {
            }
        }
    }

    public static Collection<RenderBundle> activeBundles() {
        return ACTIVE.values();
    }
}