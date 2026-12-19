package org.julihyrostudio.easypipe.production.shared.registry;

import org.julihyrostudio.easypipe.production.api.EasyPipeApi;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.port.ContainerPortAdapter;
import org.julihyrostudio.easypipe.production.api.port.ItemContainerPort;

import java.util.Optional;

public final class ContainerPortResolver {
    private ContainerPortResolver() {
    }

    public static Optional<ItemContainerPort> resolve(Object worldContext, PipePos containerPos, PipeDir accessFace) {
        for (ContainerPortAdapter adapter : EasyPipeApi.containerAdapters()) {
            Optional<ItemContainerPort> port = adapter.resolve(worldContext, containerPos, accessFace);
            if (port.isPresent()) {
                return port;
            }
        }
        return Optional.empty();
    }
}
