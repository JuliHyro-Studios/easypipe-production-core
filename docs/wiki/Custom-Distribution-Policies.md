# Custom Distribution Policies

`DistributionPolicy` decides how an exported stack of `totalAmount` items is divided across all valid destination sinks (`SinkSnapshot`).

Each `SinkSnapshot` gives you:

- `pipePos()` — position of the receiving node
- `dir()` — face pointing into the destination container
- `priority()` — configured Storage Bus priority (`-10` to `+10`)
- `distance()` — BFS hop distance from the exporter
- `availableCapacity()` — free room after subtracting already-reserved in-transit bundles

## Complete example (Nearest-First)

```java
package com.example.myaddon;

import org.julihyrostudio.easypipe.production.api.EasyPipeApi;
import org.julihyrostudio.easypipe.production.api.policy.AllocationPlan;
import org.julihyrostudio.easypipe.production.api.policy.DistributionPolicy;
import org.julihyrostudio.easypipe.production.api.policy.SinkSnapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class NearestFirstPolicy implements DistributionPolicy {
    public static final String ID = "myaddon:nearest_first";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public List<AllocationPlan> allocate(int totalAmount, List<SinkSnapshot> sinks, int roundRobinCursor) {
        if (totalAmount <= 0 || sinks.isEmpty()) {
            return List.of();
        }
        List<SinkSnapshot> ordered = new ArrayList<>(sinks);
        ordered.sort(Comparator
                .comparingInt(SinkSnapshot::priority).reversed()
                .thenComparingInt(SinkSnapshot::distance));

        List<AllocationPlan> plans = new ArrayList<>();
        int remaining = totalAmount;
        for (SinkSnapshot sink : ordered) {
            if (remaining <= 0) {
                break;
            }
            int send = Math.min(remaining, sink.availableCapacity());
            if (send > 0) {
                plans.add(new AllocationPlan(sink.pipePos(), sink.dir(), send));
                remaining -= send;
            }
        }
        return plans;
    }

    public static void register() {
        EasyPipeApi.registerDistributionPolicy(new NearestFirstPolicy());
    }
}
```

You can look up any registered policy later with `EasyPipeApi.findPolicy(NearestFirstPolicy.ID)`.
