# 3D Preview API

External mods can reuse EasyPipe's **3-Tab 3D Network Control Center** (orbit/zoom camera, Double Chest rendering, scrollbars, tooltips, and dynamic buttons) without writing a single line of GUI code.

## 1. Server / Shared: `NetworkPreviewProvider`

Register a provider through `EasyPipeApi.registerPreviewProvider(...)` to supply network snapshots and dynamic sidebar buttons (`PreviewAction`):

```java
package com.example.myaddon;

import org.julihyrostudio.easypipe.production.api.EasyPipeApi;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NetworkPreviewSnapshot;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NodePreview;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewProvider;
import org.julihyrostudio.easypipe.production.api.preview.PreviewAction;

import java.util.List;
import java.util.Optional;

public final class MyModPreviewProvider implements NetworkPreviewProvider {
    @Override
    public String id() {
        return "myaddon";
    }

    @Override
    public int priority() {
        return 5;
    }

    @Override
    public Optional<NetworkPreviewSnapshot> buildSnapshot(Object worldContext, PipePos originPos) {
        // Return a populated NetworkPreviewSnapshot for blocks owned by your mod,
        // or Optional.empty() for blocks you do not handle.
        return Optional.empty();
    }

    @Override
    public List<PreviewAction> actionsFor(NodePreview node, PipeDir faceDir) {
        return List.of(
                new PreviewAction("toggle_mode", "TOGGLE", 0xFF38BDF8, false)
        );
    }

    @Override
    public void handleAction(String actionId, Object worldContext, PipePos nodePos, PipeDir faceDir) {
        if ("toggle_mode".equals(actionId)) {
            // Apply your server-side state change here
        }
    }

    public static void register() {
        EasyPipeApi.registerPreviewProvider(new MyModPreviewProvider());
    }
}
```

## 2. Client (NeoForge): `EasyPipeClientPreviewApi`

Open the 3D Control Center with any `NetworkPreviewSnapshot` and an optional `PreviewActionHandler` callback:

```java
EasyPipeClientPreviewApi.open(snapshot, (actionId, nodePos, faceDir) -> {
    // Send your mod's packet to the server when a dynamic button is clicked
});
```

## 3. Optional 3D overlays: `PreviewNodeRenderer`

If your addon wants to draw custom beams, highlights, or extra geometry inside the 3D viewport, register a `PreviewNodeRenderer`:

```java
EasyPipeClientPreviewApi.registerNodeRenderer((snapshot, poseStack, buffers, partialTick) -> {
    // Render custom 3D overlays inside EasyPipe's preview camera space
});
```

## Double Chests & multiblock containers

Group multi-block structures under the same `structureId` in `ContainerPreview` with their blockstate properties stored in `ContainerPart.stateProperties()`. EasyPipe renders each part in place and draws one unified bounding box around the structure.
