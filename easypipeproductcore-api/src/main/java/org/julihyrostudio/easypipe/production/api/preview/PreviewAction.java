package org.julihyrostudio.easypipe.production.api.preview;

/**
 * Pure-Java button/action descriptor rendered dynamically in the 3D Virtual Preview sidebar.
 */
public record PreviewAction(
        String id,
        String label,
        int accentColor,
        boolean active
) {
}
