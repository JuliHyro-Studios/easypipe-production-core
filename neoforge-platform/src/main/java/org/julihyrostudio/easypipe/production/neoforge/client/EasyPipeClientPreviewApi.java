package org.julihyrostudio.easypipe.production.neoforge.client;

import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NetworkPreviewSnapshot;
import org.julihyrostudio.easypipe.production.api.preview.PreviewActionHandler;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Zero-GUI-Code entry point for external mods that want to reuse EasyPipe's
 * 3D Virtual Preview Screen without re-implementing camera, lighting, scrollbars, or UI chrome.
 */
public final class EasyPipeClientPreviewApi {
    private static final List<PreviewNodeRenderer> NODE_RENDERERS = new CopyOnWriteArrayList<>();

    private EasyPipeClientPreviewApi() {
    }

    public static void open(NetworkPreviewSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        NetworkPreviewScreen.openOrRefresh(snapshot, null);
    }

    public static void open(NetworkPreviewSnapshot snapshot, PreviewActionHandler actionHandler) {
        Objects.requireNonNull(snapshot, "snapshot");
        NetworkPreviewScreen.openOrRefresh(snapshot, actionHandler);
    }

    public static void registerNodeRenderer(PreviewNodeRenderer renderer) {
        Objects.requireNonNull(renderer, "renderer");
        if (!NODE_RENDERERS.contains(renderer)) {
            NODE_RENDERERS.add(renderer);
        }
    }

    public static List<PreviewNodeRenderer> nodeRenderers() {
        return List.copyOf(NODE_RENDERERS);
    }

    public static void clearRenderersForTest() {
        NODE_RENDERERS.clear();
    }
}
