package org.julihyrostudio.easypipe.production.api.preview;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;

import java.util.List;
import java.util.Optional;

public interface NetworkPreviewProvider {
    String id();

    default int priority() {
        return 0;
    }

    Optional<NetworkPreviewData.NetworkPreviewSnapshot> buildSnapshot(Object worldContext, PipePos originPos);

    default List<PreviewAction> actionsFor(NetworkPreviewData.NodePreview node, PipeDir faceDir) {
        return List.of();
    }

    default void handleAction(String actionId, Object worldContext, PipePos nodePos, PipeDir faceDir) {
    }
}
