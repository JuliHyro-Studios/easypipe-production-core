package org.julihyrostudio.easypipe.production.api.preview;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.FaceState;

import java.util.List;
import java.util.Map;

public final class NetworkPreviewData {
    private NetworkPreviewData() {
    }

    public record BusPreview(
            FaceState state,
            int level,
            int intervalTicks,
            int batchCount,
            int priority,
            int upgrades,
            int accentColor,
            List<PreviewAction> actions
    ) {
        public BusPreview {
            actions = actions == null ? List.of() : List.copyOf(actions);
        }

        public BusPreview(
                FaceState state,
                int level,
                int intervalTicks,
                int batchCount,
                int priority,
                int upgrades
        ) {
            this(state, level, intervalTicks, batchCount, priority, upgrades, 0, List.of());
        }
    }

    public record NodePreview(
            PipePos pos,
            String blockId,
            int tier,
            int pipeLevel,
            double speed,
            int maxBundle,
            int pipeUpgrades,
            Map<PipeDir, BusPreview> faces,
            int accentColor,
            String label,
            List<PreviewAction> actions
    ) {
        public NodePreview {
            faces = faces == null ? Map.of() : Map.copyOf(faces);
            actions = actions == null ? List.of() : List.copyOf(actions);
        }

        public NodePreview(
                PipePos pos,
                String blockId,
                int tier,
                int pipeLevel,
                double speed,
                int maxBundle,
                int pipeUpgrades,
                Map<PipeDir, BusPreview> faces
        ) {
            this(pos, blockId, tier, pipeLevel, speed, maxBundle, pipeUpgrades, faces, 0, "", List.of());
        }
    }

    /**
     * One physical block belonging to a container or multiblock structure.
     * stateProperties keeps exact serialized blockstate properties (e.g. facing=west, type=left)
     * so Double Chests and multiblocks render accurately in the 3D Virtual Preview.
     */
    public record ContainerPart(
            PipePos pos,
            String blockId,
            Map<String, String> stateProperties
    ) {
        public ContainerPart {
            stateProperties = stateProperties == null ? Map.of() : Map.copyOf(stateProperties);
        }

        public ContainerPart(PipePos pos, String blockId) {
            this(pos, blockId, Map.of());
        }
    }

    /**
     * A container or multiblock structure grouped under one unique structureId so multiple pipes
     * connecting to different faces/ports never duplicate or miscount the structure.
     */
    public record ContainerPreview(
            String structureId,
            List<ContainerPart> parts,
            String displayName,
            int accentColor
    ) {
        public ContainerPreview {
            parts = parts == null ? List.of() : List.copyOf(parts);
            displayName = displayName == null ? "" : displayName;
        }

        public ContainerPreview(PipePos pos, String blockId) {
            this(
                    pos.x() + "," + pos.y() + "," + pos.z(),
                    List.of(new ContainerPart(pos, blockId, Map.of())),
                    "",
                    0
            );
        }

        public PipePos primaryPos() {
            return parts.isEmpty() ? new PipePos(0, 0, 0) : parts.get(0).pos();
        }
    }

    public record NetworkPreviewSnapshot(
            String title,
            String providerId,
            String badgeText,
            int badgeColor,
            int totalPipes,
            int exportBuses,
            int importBuses,
            int disabledBuses,
            int activeBundles,
            boolean backpressured,
            int totalPipeUpgrades,
            int totalBusUpgrades,
            double avgSpeed,
            double maxSpeed,
            List<NodePreview> nodes,
            List<ContainerPreview> containers,
            List<DeadlockIssue> issues,
            List<NetworkLogEntry> logs
    ) {
        public NetworkPreviewSnapshot {
            providerId = providerId == null ? "easypipeproductcore" : providerId;
            badgeText = badgeText == null ? "" : badgeText;
            nodes = nodes == null ? List.of() : List.copyOf(nodes);
            containers = containers == null ? List.of() : List.copyOf(containers);
            issues = issues == null ? List.of() : List.copyOf(issues);
            logs = logs == null ? List.of() : List.copyOf(logs);
        }

        public NetworkPreviewSnapshot(
                String title,
                String providerId,
                String badgeText,
                int badgeColor,
                int totalPipes,
                int exportBuses,
                int importBuses,
                int disabledBuses,
                int activeBundles,
                boolean backpressured,
                int totalPipeUpgrades,
                int totalBusUpgrades,
                double avgSpeed,
                double maxSpeed,
                List<NodePreview> nodes,
                List<ContainerPreview> containers
        ) {
            this(
                    title, providerId, badgeText, badgeColor,
                    totalPipes, exportBuses, importBuses, disabledBuses,
                    activeBundles, backpressured, totalPipeUpgrades, totalBusUpgrades,
                    avgSpeed, maxSpeed, nodes, containers, List.of(), List.of()
            );
        }

        public NetworkPreviewSnapshot(
                String title,
                int totalPipes,
                int exportBuses,
                int importBuses,
                int disabledBuses,
                int activeBundles,
                boolean backpressured,
                int totalPipeUpgrades,
                int totalBusUpgrades,
                double avgSpeed,
                double maxSpeed,
                List<NodePreview> nodes,
                List<ContainerPreview> containers
        ) {
            this(
                    title, "easypipeproductcore", "", 0,
                    totalPipes, exportBuses, importBuses, disabledBuses,
                    activeBundles, backpressured, totalPipeUpgrades, totalBusUpgrades,
                    avgSpeed, maxSpeed, nodes, containers, List.of(), List.of()
            );
        }
    }
}
