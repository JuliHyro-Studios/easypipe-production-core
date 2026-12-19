package org.julihyrostudio.easypipe.production.api.preview;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;

/**
 * Callback invoked when a user clicks a dynamic PreviewAction button in the 3D Virtual Preview GUI.
 */
@FunctionalInterface
public interface PreviewActionHandler {
    void onAction(String actionId, PipePos nodePos, PipeDir faceDir);
}
