package org.julihyrostudio.easypipe.production.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NetworkPreviewSnapshot;

/**
 * Optional client-side render hook allowing external mods to draw custom 3D overlays,
 * beams, or custom machine models inside EasyPipe's 3D Virtual Preview viewport.
 */
@FunctionalInterface
public interface PreviewNodeRenderer {
    void render(
            NetworkPreviewSnapshot snapshot,
            PoseStack poseStack,
            MultiBufferSource buffers,
            float partialTick
    );
}
