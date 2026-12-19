package org.julihyrostudio.easypipe.production.shared;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.policy.AllocationPlan;
import org.julihyrostudio.easypipe.production.api.policy.SinkSnapshot;
import org.julihyrostudio.easypipe.production.shared.policy.EvenSplitPolicy;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EvenSplitPolicyTest {
    private final EvenSplitPolicy policy = new EvenSplitPolicy();

    @Test
    void splitsTwelveItemsEvenlyAcrossThreeOpenSinks() {
        List<SinkSnapshot> sinks = List.of(
                new SinkSnapshot(new PipePos(1, 0, 0), PipeDir.EAST, 0, 1, 64),
                new SinkSnapshot(new PipePos(2, 0, 0), PipeDir.EAST, 0, 2, 64),
                new SinkSnapshot(new PipePos(3, 0, 0), PipeDir.EAST, 0, 3, 64)
        );

        List<AllocationPlan> plans = policy.allocate(12, sinks, 0);
        assertEquals(3, plans.size());
        assertEquals(4, plans.get(0).amount());
        assertEquals(4, plans.get(1).amount());
        assertEquals(4, plans.get(2).amount());
    }

    @Test
    void redistributesRemainderWhenOneSinkHasLimitedCapacity() {
        List<SinkSnapshot> sinks = List.of(
                new SinkSnapshot(new PipePos(1, 0, 0), PipeDir.EAST, 0, 1, 2),
                new SinkSnapshot(new PipePos(2, 0, 0), PipeDir.EAST, 0, 2, 64),
                new SinkSnapshot(new PipePos(3, 0, 0), PipeDir.EAST, 0, 3, 64)
        );

        List<AllocationPlan> plans = policy.allocate(12, sinks, 0);
        int sum = plans.stream().mapToInt(AllocationPlan::amount).sum();
        assertEquals(12, sum);
        assertEquals(2, plans.get(0).amount());
        assertEquals(5, plans.get(1).amount());
        assertEquals(5, plans.get(2).amount());
    }
}
