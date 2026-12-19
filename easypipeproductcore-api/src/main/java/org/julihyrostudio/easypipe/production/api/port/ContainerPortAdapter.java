package org.julihyrostudio.easypipe.production.api.port;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;

import java.util.Optional;

public interface ContainerPortAdapter {
    default int priority() {
        return 0;
    }

    Optional<ItemContainerPort> resolve(Object worldContext, PipePos containerPos, PipeDir accessFace);
}
