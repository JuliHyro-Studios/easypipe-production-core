package org.julihyrostudio.easypipe.production.api.policy;

import java.util.List;

public interface DistributionPolicy {
    String id();

    List<AllocationPlan> allocate(int totalAmount, List<SinkSnapshot> sinks, int roundRobinCursor);
}
