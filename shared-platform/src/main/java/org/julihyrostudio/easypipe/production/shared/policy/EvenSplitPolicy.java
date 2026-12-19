package org.julihyrostudio.easypipe.production.shared.policy;

import org.julihyrostudio.easypipe.production.api.policy.AllocationPlan;
import org.julihyrostudio.easypipe.production.api.policy.DistributionPolicy;
import org.julihyrostudio.easypipe.production.api.policy.SinkSnapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class EvenSplitPolicy implements DistributionPolicy {
    public static final String ID = "easypipeproductcore:even_split";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public List<AllocationPlan> allocate(int totalAmount, List<SinkSnapshot> sinks, int roundRobinCursor) {
        if (totalAmount <= 0 || sinks.isEmpty()) {
            return List.of();
        }

        List<SinkSnapshot> eligible = new ArrayList<>();
        for (SinkSnapshot s : sinks) {
            if (s.availableCapacity() > 0) {
                eligible.add(s);
            }
        }
        if (eligible.isEmpty()) {
            return List.of();
        }

        eligible.sort(Comparator.comparingInt(SinkSnapshot::priority).reversed()
                .thenComparingInt(SinkSnapshot::distance));

        int highestPriority = eligible.get(0).priority();
        List<SinkSnapshot> topTier = new ArrayList<>();
        for (SinkSnapshot s : eligible) {
            if (s.priority() == highestPriority) {
                topTier.add(s);
            }
        }

        int n = topTier.size();
        int[] assigned = new int[n];
        int[] remainingCap = new int[n];
        for (int i = 0; i < n; i++) {
            remainingCap[i] = topTier.get(i).availableCapacity();
        }

        int remaining = totalAmount;
        int start = Math.floorMod(roundRobinCursor, n);

        // Water-filling even split with capacity clamping
        while (remaining > 0) {
            int activeCount = 0;
            for (int c : remainingCap) {
                if (c > 0) {
                    activeCount++;
                }
            }
            if (activeCount == 0) {
                break;
            }
            int share = Math.max(1, remaining / activeCount);
            boolean progressed = false;

            for (int offset = 0; offset < n && remaining > 0; offset++) {
                int idx = (start + offset) % n;
                if (remainingCap[idx] <= 0) {
                    continue;
                }
                int take = Math.min(share, Math.min(remainingCap[idx], remaining));
                if (take > 0) {
                    assigned[idx] += take;
                    remainingCap[idx] -= take;
                    remaining -= take;
                    progressed = true;
                }
            }
            if (!progressed) {
                break;
            }
        }

        List<AllocationPlan> plans = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (assigned[i] > 0) {
                SinkSnapshot s = topTier.get(i);
                plans.add(new AllocationPlan(s.pipePos(), s.dir(), assigned[i]));
            }
        }
        return plans;
    }
}
