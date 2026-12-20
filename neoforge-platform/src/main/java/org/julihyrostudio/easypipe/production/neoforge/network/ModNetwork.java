package org.julihyrostudio.easypipe.production.neoforge.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.julihyrostudio.easypipe.production.api.ModInfo;
import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.api.EasyPipeApi;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.BusPreview;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.ContainerPart;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.ContainerPreview;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NetworkPreviewSnapshot;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NodePreview;
import org.julihyrostudio.easypipe.production.api.preview.DeadlockIssue;
import org.julihyrostudio.easypipe.production.api.preview.NetworkLogEntry;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewProvider;
import org.julihyrostudio.easypipe.production.api.preview.PreviewAction;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModItems;
import org.julihyrostudio.easypipe.production.shared.network.NetworkDeadlockDetector;
import org.julihyrostudio.easypipe.production.shared.network.NetworkDiagnosticsV6;
import org.julihyrostudio.easypipe.production.shared.network.NetworkLogManager;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.julihyrostudio.easypipe.production.api.bus.RedstoneMode;
import org.julihyrostudio.easypipe.production.api.filter.FilterCardData;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModDataComponents;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211Converters;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211WorldPort;
import org.julihyrostudio.easypipe.production.neoforge.EasyPipeNeoForge;
import org.julihyrostudio.easypipe.production.neoforge.block.EasyPipeBlock;
import org.julihyrostudio.easypipe.production.neoforge.block.FaceStateProperty;
import org.julihyrostudio.easypipe.production.neoforge.block.StorageBusBlockEntity;
import org.julihyrostudio.easypipe.production.neoforge.block.PipeBlockEntity;
import org.julihyrostudio.easypipe.production.neoforge.client.ClientBundleTracker;
import org.julihyrostudio.easypipe.production.neoforge.client.EasyPipeClientPreviewApi;
import org.julihyrostudio.easypipe.production.shared.network.NetworkStats;
import org.julihyrostudio.easypipe.production.shared.network.PipeSyncEvent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ModNetwork {
    public static final NetworkLogManager LOG_MANAGER = new NetworkLogManager();
    private ModNetwork() {
    }

    public record BundleSyncPayload(
            String eventType,
            UUID bundleId,
            String itemId,
            int count,
            List<PipePos> route,
            double blocksPerTick,
            long startTick,
            boolean returning,
            boolean backpressured
    ) implements CustomPacketPayload {
        public static final Type<BundleSyncPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ModInfo.MOD_ID, "bundle_sync"));

        public static final StreamCodec<FriendlyByteBuf, BundleSyncPayload> STREAM_CODEC =
                StreamCodec.of(BundleSyncPayload::encode, BundleSyncPayload::decode);

        private static void encode(FriendlyByteBuf buf, BundleSyncPayload p) {
            buf.writeUtf(p.eventType);
            buf.writeBoolean(p.bundleId != null);
            if (p.bundleId != null) {
                buf.writeUUID(p.bundleId);
            }
            buf.writeUtf(p.itemId);
            buf.writeVarInt(p.count);
            buf.writeVarInt(p.route.size());
            for (PipePos pos : p.route) {
                buf.writeVarInt(pos.x());
                buf.writeVarInt(pos.y());
                buf.writeVarInt(pos.z());
            }
            buf.writeDouble(p.blocksPerTick);
            buf.writeVarLong(p.startTick);
            buf.writeBoolean(p.returning);
            buf.writeBoolean(p.backpressured);
        }

        private static BundleSyncPayload decode(FriendlyByteBuf buf) {
            String eventType = buf.readUtf();
            UUID id = buf.readBoolean() ? buf.readUUID() : null;
            String itemId = buf.readUtf();
            int count = buf.readVarInt();
            int routeLen = buf.readVarInt();
            List<PipePos> route = new ArrayList<>(routeLen);
            for (int i = 0; i < routeLen; i++) {
                route.add(new PipePos(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
            }
            double speed = buf.readDouble();
            long startTick = buf.readVarLong();
            boolean returning = buf.readBoolean();
            boolean backpressured = buf.readBoolean();
            return new BundleSyncPayload(eventType, id, itemId, count, route, speed, startTick, returning, backpressured);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record PipeActionPayload(
            String action,
            BlockPos pos,
            String faceName,
            String extra
    ) implements CustomPacketPayload {
        public static final Type<PipeActionPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ModInfo.MOD_ID, "pipe_action"));

        public static final StreamCodec<FriendlyByteBuf, PipeActionPayload> STREAM_CODEC =
                StreamCodec.of(PipeActionPayload::encode, PipeActionPayload::decode);

        private static void encode(FriendlyByteBuf buf, PipeActionPayload p) {
            buf.writeUtf(p.action);
            buf.writeBlockPos(p.pos);
            buf.writeUtf(p.faceName);
            buf.writeUtf(p.extra);
        }

        private static PipeActionPayload decode(FriendlyByteBuf buf) {
            return new PipeActionPayload(buf.readUtf(), buf.readBlockPos(), buf.readUtf(), buf.readUtf());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SnapshotBusEntry(
            FaceState state,
            int level,
            int intervalTicks,
            int batchCount,
            int priority,
            int upgrades
    ) {
    }

    public record SnapshotNodeEntry(
            PipePos pos,
            String blockId,
            int tier,
            int pipeLevel,
            double speed,
            int maxBundle,
            int pipeUpgrades,
            Map<PipeDir, SnapshotBusEntry> faces
    ) {
    }

    public record SnapshotContainerPart(
            PipePos pos,
            String blockId,
            Map<String, String> stateProperties
    ) {
    }

    public record SnapshotContainerEntry(
            String structureId,
            String displayName,
            int accentColor,
            List<SnapshotContainerPart> parts
    ) {
    }

    public record NetworkSnapshotPayload(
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
            List<SnapshotNodeEntry> nodes,
            List<SnapshotContainerEntry> containers,
            List<DeadlockIssue> issues,
            List<NetworkLogEntry> logs
    ) implements CustomPacketPayload {
        public static final Type<NetworkSnapshotPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ModInfo.MOD_ID, "network_snapshot"));

        public static final StreamCodec<FriendlyByteBuf, NetworkSnapshotPayload> STREAM_CODEC =
                StreamCodec.of(NetworkSnapshotPayload::encode, NetworkSnapshotPayload::decode);

        private static void encode(FriendlyByteBuf buf, NetworkSnapshotPayload p) {
            buf.writeVarInt(p.totalPipes);
            buf.writeVarInt(p.exportBuses);
            buf.writeVarInt(p.importBuses);
            buf.writeVarInt(p.disabledBuses);
            buf.writeVarInt(p.activeBundles);
            buf.writeBoolean(p.backpressured);
            buf.writeVarInt(p.totalPipeUpgrades);
            buf.writeVarInt(p.totalBusUpgrades);
            buf.writeDouble(p.avgSpeed);
            buf.writeDouble(p.maxSpeed);

            buf.writeVarInt(p.nodes.size());
            for (SnapshotNodeEntry n : p.nodes) {
                buf.writeVarInt(n.pos.x());
                buf.writeVarInt(n.pos.y());
                buf.writeVarInt(n.pos.z());
                buf.writeUtf(n.blockId);
                buf.writeVarInt(n.tier);
                buf.writeVarInt(n.pipeLevel);
                buf.writeDouble(n.speed);
                buf.writeVarInt(n.maxBundle);
                buf.writeVarInt(n.pipeUpgrades);
                for (PipeDir d : PipeDir.values()) {
                    SnapshotBusEntry b = n.faces.getOrDefault(d, new SnapshotBusEntry(FaceState.NONE, 1, 20, 4, 0, 0));
                    buf.writeVarInt(b.state.ordinal());
                    buf.writeVarInt(b.level);
                    buf.writeVarInt(b.intervalTicks);
                    buf.writeVarInt(b.batchCount);
                    buf.writeVarInt(b.priority);
                    buf.writeVarInt(b.upgrades);
                }
            }

            buf.writeVarInt(p.containers.size());
            for (SnapshotContainerEntry c : p.containers) {
                buf.writeUtf(c.structureId);
                buf.writeUtf(c.displayName);
                buf.writeVarInt(c.accentColor);
                buf.writeVarInt(c.parts.size());
                for (SnapshotContainerPart part : c.parts) {
                    buf.writeVarInt(part.pos.x());
                    buf.writeVarInt(part.pos.y());
                    buf.writeVarInt(part.pos.z());
                    buf.writeUtf(part.blockId);
                    buf.writeVarInt(part.stateProperties.size());
                    for (Map.Entry<String, String> prop : part.stateProperties.entrySet()) {
                        buf.writeUtf(prop.getKey());
                        buf.writeUtf(prop.getValue());
                    }
                }
            }

            buf.writeVarInt(p.issues.size());
            for (DeadlockIssue issue : p.issues) {
                buf.writeUtf(issue.code());
                buf.writeVarInt(issue.severity().ordinal());
                buf.writeUtf(issue.message());
                buf.writeVarInt(issue.affectedPositions().size());
                for (PipePos ap : issue.affectedPositions()) {
                    buf.writeVarInt(ap.x());
                    buf.writeVarInt(ap.y());
                    buf.writeVarInt(ap.z());
                }
                buf.writeVarInt(issue.affectedFaces().size());
                for (PipeDir af : issue.affectedFaces()) {
                    buf.writeVarInt(af.ordinal());
                }
            }

            buf.writeVarInt(p.logs.size());
            for (NetworkLogEntry entry : p.logs) {
                buf.writeLong(entry.epochMillis());
                buf.writeVarInt(entry.severity().ordinal());
                buf.writeUtf(entry.source());
                buf.writeUtf(entry.message());
            }
        }

        private static NetworkSnapshotPayload decode(FriendlyByteBuf buf) {
            int totalPipes = buf.readVarInt();
            int exportBuses = buf.readVarInt();
            int importBuses = buf.readVarInt();
            int disabledBuses = buf.readVarInt();
            int activeBundles = buf.readVarInt();
            boolean backpressured = buf.readBoolean();
            int totalPipeUpgrades = buf.readVarInt();
            int totalBusUpgrades = buf.readVarInt();
            double avgSpeed = buf.readDouble();
            double maxSpeed = buf.readDouble();

            int nodeCount = buf.readVarInt();
            List<SnapshotNodeEntry> nodes = new ArrayList<>(nodeCount);
            FaceState[] states = FaceState.values();
            for (int i = 0; i < nodeCount; i++) {
                PipePos pos = new PipePos(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
                String blockId = buf.readUtf();
                int tier = buf.readVarInt();
                int pipeLevel = buf.readVarInt();
                double speed = buf.readDouble();
                int maxBundle = buf.readVarInt();
                int pipeUpgrades = buf.readVarInt();
                Map<PipeDir, SnapshotBusEntry> faces = new EnumMap<>(PipeDir.class);
                for (PipeDir d : PipeDir.values()) {
                    int ord = Math.max(0, Math.min(states.length - 1, buf.readVarInt()));
                    faces.put(d, new SnapshotBusEntry(
                            states[ord], buf.readVarInt(), buf.readVarInt(),
                            buf.readVarInt(), buf.readVarInt(), buf.readVarInt()
                    ));
                }
                nodes.add(new SnapshotNodeEntry(pos, blockId, tier, pipeLevel, speed, maxBundle, pipeUpgrades, faces));
            }

            int contCount = buf.readVarInt();
            List<SnapshotContainerEntry> containers = new ArrayList<>(contCount);
            for (int i = 0; i < contCount; i++) {
                String structureId = buf.readUtf();
                String displayName = buf.readUtf();
                int accentColor = buf.readVarInt();
                int partCount = buf.readVarInt();
                List<SnapshotContainerPart> parts = new ArrayList<>(partCount);
                for (int j = 0; j < partCount; j++) {
                    PipePos pos = new PipePos(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
                    String blockId = buf.readUtf();
                    int propCount = buf.readVarInt();
                    Map<String, String> props = new LinkedHashMap<>();
                    for (int k = 0; k < propCount; k++) {
                        props.put(buf.readUtf(), buf.readUtf());
                    }
                    parts.add(new SnapshotContainerPart(pos, blockId, props));
                }
                containers.add(new SnapshotContainerEntry(structureId, displayName, accentColor, parts));
            }

            DeadlockIssue.Severity[] severities = DeadlockIssue.Severity.values();
            PipeDir[] dirs = PipeDir.values();

            int issueCount = buf.readVarInt();
            List<DeadlockIssue> issues = new ArrayList<>(issueCount);
            for (int i = 0; i < issueCount; i++) {
                String code = buf.readUtf();
                int sOrd = Math.max(0, Math.min(severities.length - 1, buf.readVarInt()));
                String msg = buf.readUtf();
                int pCount = buf.readVarInt();
                List<PipePos> affectedPos = new ArrayList<>(pCount);
                for (int j = 0; j < pCount; j++) {
                    affectedPos.add(new PipePos(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
                }
                int fCount = buf.readVarInt();
                List<PipeDir> affectedFaces = new ArrayList<>(fCount);
                for (int j = 0; j < fCount; j++) {
                    int dOrd = Math.max(0, Math.min(dirs.length - 1, buf.readVarInt()));
                    affectedFaces.add(dirs[dOrd]);
                }
                issues.add(new DeadlockIssue(code, severities[sOrd], msg, affectedPos, affectedFaces, List.of()));
            }

            int logCount = buf.readVarInt();
            List<NetworkLogEntry> logs = new ArrayList<>(logCount);
            for (int i = 0; i < logCount; i++) {
                long ts = buf.readLong();
                int sOrd = Math.max(0, Math.min(severities.length - 1, buf.readVarInt()));
                String src = buf.readUtf();
                String msg = buf.readUtf();
                logs.add(new NetworkLogEntry(ts, severities[sOrd], src, msg));
            }

            return new NetworkSnapshotPayload(
                    totalPipes, exportBuses, importBuses, disabledBuses,
                    activeBundles, backpressured, totalPipeUpgrades, totalBusUpgrades,
                    avgSpeed, maxSpeed, nodes, containers, issues, logs
            );
        }

        public NetworkPreviewSnapshot toApiSnapshot() {
            List<NodePreview> apiNodes = new ArrayList<>(nodes.size());
            for (SnapshotNodeEntry n : nodes) {
                Map<PipeDir, BusPreview> apiFaces = new EnumMap<>(PipeDir.class);
                for (PipeDir d : PipeDir.values()) {
                    SnapshotBusEntry b = n.faces.get(d);
                    if (b != null) {
                        apiFaces.put(d, new BusPreview(b.state, b.level, b.intervalTicks, b.batchCount, b.priority, b.upgrades));
                    }
                }
                apiNodes.add(new NodePreview(n.pos, n.blockId, n.tier, n.pipeLevel, n.speed, n.maxBundle, n.pipeUpgrades, apiFaces));
            }
            List<ContainerPreview> apiContainers = new ArrayList<>(containers.size());
            for (SnapshotContainerEntry c : containers) {
                List<ContainerPart> apiParts = new ArrayList<>(c.parts.size());
                for (SnapshotContainerPart part : c.parts) {
                    apiParts.add(new ContainerPart(part.pos, part.blockId, part.stateProperties));
                }
                apiContainers.add(new ContainerPreview(c.structureId, apiParts, c.displayName, c.accentColor));
            }
            boolean hasDeadlock = issues.stream().anyMatch(i -> i.severity() == DeadlockIssue.Severity.DEADLOCK);
            boolean hasWarning = issues.stream().anyMatch(i -> i.severity() == DeadlockIssue.Severity.WARNING);
            String badge = hasDeadlock ? "SHUTDOWN (FROZEN)" : (hasWarning ? "WARNING" : "HEALTHY");
            int badgeColor = hasDeadlock ? 0xFFEF4444 : (hasWarning ? 0xFFF59E0B : 0xFF10B981);
            return new NetworkPreviewSnapshot(
                    "EasyPipe Network Control (3D)",
                    "easypipeproductcore", badge, badgeColor,
                    totalPipes, exportBuses, importBuses, disabledBuses,
                    activeBundles, backpressured, totalPipeUpgrades, totalBusUpgrades,
                    avgSpeed, maxSpeed, apiNodes, apiContainers, issues, logs
            );
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2");
        registrar.playToClient(
                BundleSyncPayload.TYPE,
                BundleSyncPayload.STREAM_CODEC,
                ModNetwork::handleClientBundle
        );
        registrar.playToClient(
                NetworkSnapshotPayload.TYPE,
                NetworkSnapshotPayload.STREAM_CODEC,
                ModNetwork::handleClientSnapshot
        );
        registrar.playToServer(
                PipeActionPayload.TYPE,
                PipeActionPayload.STREAM_CODEC,
                ModNetwork::handleServerAction
        );
        registrar.playToServer(
                FilterCommitPayload.TYPE,
                FilterCommitPayload.STREAM_CODEC,
                ModNetwork::handleCommitFilterCard
        );
    }

    private static void handleClientBundle(BundleSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientBundleTracker.apply(payload));
    }

    private static void handleClientSnapshot(NetworkSnapshotPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> EasyPipeClientPreviewApi.open(payload.toApiSnapshot()));
    }

    private static NetworkSnapshotPayload buildSnapshot(ServerLevel level, BlockPos originPos) {
        String worldKey = level.dimension().location().toString();
        Mc1211WorldPort worldPort = new Mc1211WorldPort(level);
        PipePos origin = Mc1211Converters.toPipePos(originPos);
        Set<PipePos> members = EasyPipeNeoForge.NETWORK_MANAGER.getNetworkMembers(worldKey, origin, worldPort);
        NetworkStats stats = EasyPipeNeoForge.NETWORK_MANAGER.inspectNetwork(worldKey, origin, worldPort);

        List<SnapshotNodeEntry> nodes = new ArrayList<>();
        Map<String, SnapshotContainerEntry> containersById = new LinkedHashMap<>();
        Set<BlockPos> seenStorageBuses = new HashSet<>();
        List<DeadlockIssue> extraBusIssues = new ArrayList<>();

        for (PipePos mp : members) {
            BlockPos bp = Mc1211Converters.toMcPos(mp);
            if (!level.isLoaded(bp)) {
                continue;
            }
            BlockEntity rawBe = level.getBlockEntity(bp);
            BlockState bs = level.getBlockState(bp);
            String blockId = BuiltInRegistries.BLOCK.getKey(bs.getBlock()).toString();

            if (rawBe instanceof StorageBusBlockEntity sbBe) {
                PipeDir facingDir = sbBe.facingPipeDir();
                PortAttributes portAttr = sbBe.portAttributes();
                Map<PipeDir, SnapshotBusEntry> faces = new EnumMap<>(PipeDir.class);
                for (PipeDir dir : PipeDir.values()) {
                    FaceState st = sbBe.getFaceState(dir);
                    if (dir == facingDir) {
                        faces.put(dir, new SnapshotBusEntry(
                                st, portAttr.level(), portAttr.transferIntervalTicks(),
                                portAttr.maxTransferCount(), portAttr.priority(), sbBe.busUpgrades()
                        ));
                    } else {
                        faces.put(dir, new SnapshotBusEntry(st, 1, 20, 4, 0, 0));
                    }
                }
                PipeAttributes pAttr = sbBe.getPipeAttributes();
                nodes.add(new SnapshotNodeEntry(
                        mp, blockId, pAttr.tier(), pAttr.level(), pAttr.blocksPerTick(),
                        pAttr.maxBundleSize(), 0, faces
                ));

                if (seenStorageBuses.add(bp.immutable())) {
                    String filterTag = sbBe.filterData() != null
                            ? " · Filter: " + sbBe.filterData().name() + " (" + sbBe.filterData().mode().name() + ")"
                            : " · Filter: None";
                    String sbLabel = String.format(Locale.ROOT, "Storage Bus [%s · RS:%s]%s",
                            sbBe.mode().name(), sbBe.redstoneMode().name(), filterTag);
                    String sid = "sb:" + bp.getX() + "," + bp.getY() + "," + bp.getZ();
                    containersById.putIfAbsent(sid, new SnapshotContainerEntry(
                            sid, sbLabel, 0xFF38BDF8,
                            List.of(new SnapshotContainerPart(mp, blockId, extractStateProperties(bs)))
                    ));
                    extraBusIssues.addAll(NetworkDiagnosticsV6.analyzeFilterAndRedstone(
                            mp, sbBe.filterData(), sbBe.isRedstoneActive()
                    ));
                }

                // Also capture the container attached to the Storage Bus facing side
                BlockPos targetMcPos = bp.relative(sbBe.facingMcDir());
                if (level.isLoaded(targetMcPos) && !(level.getBlockEntity(targetMcPos) instanceof StorageBusBlockEntity)) {
                    BlockState cState = level.getBlockState(targetMcPos);
                    if (!cState.isAir() && level.getBlockEntity(targetMcPos) != null) {
                        SnapshotContainerEntry entry = captureContainerStructure(level, targetMcPos, cState);
                        containersById.putIfAbsent(entry.structureId(), entry);
                    }
                }
                continue;
            }

            if (!(rawBe instanceof PipeBlockEntity be)) {
                continue;
            }
            PipeAttributes pAttr = be.getPipeAttributes();
            Map<PipeDir, SnapshotBusEntry> faces = new EnumMap<>(PipeDir.class);

            for (PipeDir dir : PipeDir.values()) {
                FaceState st = be.getFaceState(dir);
                PortAttributes portAttr = be.getPortAttributes(dir);
                faces.put(dir, new SnapshotBusEntry(
                        st, portAttr.level(), portAttr.transferIntervalTicks(),
                        portAttr.maxTransferCount(), portAttr.priority(), be.getBusUpgrades(dir)
                ));
            }

            nodes.add(new SnapshotNodeEntry(
                    mp, blockId, pAttr.tier(), pAttr.level(), pAttr.blocksPerTick(),
                    pAttr.maxBundleSize(), be.getPipeUpgrades(), faces
            ));
        }

        List<SnapshotContainerEntry> containerList = new ArrayList<>(containersById.values());
        List<NodePreview> apiNodes = new ArrayList<>(nodes.size());
        for (SnapshotNodeEntry n : nodes) {
            Map<PipeDir, BusPreview> apiFaces = new EnumMap<>(PipeDir.class);
            for (PipeDir d : PipeDir.values()) {
                SnapshotBusEntry b = n.faces.get(d);
                if (b != null) {
                    apiFaces.put(d, new BusPreview(b.state, b.level, b.intervalTicks, b.batchCount, b.priority, b.upgrades));
                }
            }
            apiNodes.add(new NodePreview(n.pos, n.blockId, n.tier, n.pipeLevel, n.speed, n.maxBundle, n.pipeUpgrades, apiFaces));
        }
        List<ContainerPreview> apiContainers = new ArrayList<>(containerList.size());
        for (SnapshotContainerEntry c : containerList) {
            List<ContainerPart> apiParts = new ArrayList<>(c.parts.size());
            for (SnapshotContainerPart part : c.parts) {
                apiParts.add(new ContainerPart(part.pos, part.blockId, part.stateProperties));
            }
            apiContainers.add(new ContainerPreview(c.structureId, apiParts, c.displayName, c.accentColor));
        }

        List<DeadlockIssue> issues = new ArrayList<>(NetworkDeadlockDetector.analyze(apiNodes, apiContainers, stats.activeBundles(), stats.backpressured()));
        issues.addAll(NetworkDiagnosticsV6.analyzeWeakestLink(apiNodes));
        issues.addAll(extraBusIssues);
        String logKey = computeNetworkLogKey(worldKey, members, origin);
        DeadlockIssue deadlockIssue = null;
        for (DeadlockIssue issue : issues) {
            if (issue.severity() == DeadlockIssue.Severity.DEADLOCK) {
                deadlockIssue = issue;
                break;
            }
        }
        if (deadlockIssue != null) {
            boolean entered = EasyPipeNeoForge.NETWORK_MANAGER.setNetworkShutdown(worldKey, origin, worldPort, true, deadlockIssue.code());
            if (entered) {
                LOG_MANAGER.log(logKey, DeadlockIssue.Severity.DEADLOCK, "SHUTDOWN",
                        "Network FROZEN (all buses stopped & bundles paused): " + deadlockIssue.code());
            }
        } else {
            boolean recovered = EasyPipeNeoForge.NETWORK_MANAGER.setNetworkShutdown(worldKey, origin, worldPort, false, "");
            if (recovered) {
                LOG_MANAGER.log(logKey, DeadlockIssue.Severity.INFO, "RECOVERY",
                        "Deadlock cleared — network resumed normal operation.");
            }
        }
        if (!issues.isEmpty()) {
            DeadlockIssue top = issues.get(0);
            LOG_MANAGER.log(logKey, top.severity(), top.code(), top.message());
        }
        List<NetworkLogEntry> logs = LOG_MANAGER.getLogs(logKey);

        return new NetworkSnapshotPayload(
                stats.totalPipes(), stats.exportBuses(), stats.importBuses(), stats.disabledBuses(),
                stats.activeBundles(), stats.backpressured(), stats.totalPipeUpgrades(), stats.totalBusUpgrades(),
                stats.avgSpeedBlocksPerTick(), stats.maxSpeedBlocksPerTick(),
                nodes, containerList, issues, logs
        );
    }

    private static SnapshotContainerEntry captureContainerStructure(ServerLevel level, BlockPos pos, BlockState state) {
        String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        PipePos pipePos = Mc1211Converters.toPipePos(pos);

        // Automatically capture both halves of a Double Chest as one single structure
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)) {
            ChestType type = state.getValue(ChestBlock.TYPE);
            if (type != ChestType.SINGLE) {
                Direction connected = ChestBlock.getConnectedDirection(state);
                BlockPos otherPos = pos.relative(connected);
                if (level.isLoaded(otherPos)) {
                    BlockState otherState = level.getBlockState(otherPos);
                    if (otherState.is(state.getBlock()) && otherState.hasProperty(ChestBlock.TYPE)
                            && otherState.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                        BlockPos minPos = pos.compareTo(otherPos) <= 0 ? pos : otherPos;
                        String structureId = "chest:" + minPos.getX() + "," + minPos.getY() + "," + minPos.getZ();
                        PipePos otherPipePos = Mc1211Converters.toPipePos(otherPos);
                        String otherBlockId = BuiltInRegistries.BLOCK.getKey(otherState.getBlock()).toString();
                        List<SnapshotContainerPart> parts = List.of(
                                new SnapshotContainerPart(pipePos, blockId, extractStateProperties(state)),
                                new SnapshotContainerPart(otherPipePos, otherBlockId, extractStateProperties(otherState))
                        );
                        return new SnapshotContainerEntry(structureId, "Double Chest", 0xFFF59E0B, parts);
                    }
                }
            }
        }

        String structureId = pos.getX() + "," + pos.getY() + "," + pos.getZ();
        List<SnapshotContainerPart> parts = List.of(
                new SnapshotContainerPart(pipePos, blockId, extractStateProperties(state))
        );
        return new SnapshotContainerEntry(structureId, "", 0, parts);
    }

    private static Map<String, String> extractStateProperties(BlockState state) {
        Map<String, String> props = new LinkedHashMap<>();
        for (Property<?> prop : state.getProperties()) {
            props.put(prop.getName(), propertyValueName(state, prop));
        }
        return props;
    }

    private static <T extends Comparable<T>> String propertyValueName(BlockState state, Property<T> prop) {
        return prop.getName(state.getValue(prop));
    }

    private static void handleServerAction(PipeActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            BlockPos pos = payload.pos();
            if (!level.isLoaded(pos)) {
                return;
            }
            BlockEntity targetBe = level.getBlockEntity(pos);
            if (targetBe instanceof StorageBusBlockEntity sbBe) {
                handleStorageBusAction(player, level, pos, sbBe, payload);
                return;
            }
            if (!(targetBe instanceof PipeBlockEntity be)) {
                return;
            }
            PipeDir face = null;
            if (!payload.faceName().isEmpty()) {
                try {
                    face = PipeDir.valueOf(payload.faceName());
                } catch (IllegalArgumentException ignored) {
                    face = null;
                }
            }

            switch (payload.action()) {
                case "INSPECT_NETWORK" -> PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
                case "INSPECT_NODE" -> {
                    if (face != null && be.getFaceState(face).isContainerBus()) {
                        FaceState st = be.getFaceState(face);
                        PortAttributes attr = be.getPortAttributes(face);
                        player.displayClientMessage(Component.literal(String.format(
                                Locale.ROOT,
                                "Storage Bus [%s] %s | Lv.%d/%d | %dt | Batch %d | Prio %d",
                                face.name(), st.name(), attr.level(), PortAttributes.MAX_LEVEL,
                                attr.transferIntervalTicks(), attr.maxTransferCount(), attr.priority()
                        )), true);
                    } else {
                        PipeAttributes pAttr = be.getPipeAttributes();
                        player.displayClientMessage(Component.literal(String.format(
                                Locale.ROOT,
                                "Pipe [Tier %d] | Lv.%d/%d | %.2f b/t | Bundle %d",
                                pAttr.tier(), pAttr.level(), PipeAttributes.MAX_LEVEL,
                                pAttr.blocksPerTick(), pAttr.maxBundleSize()
                        )), true);
                    }
                }
                case "TOGGLE_BUS" -> {
                    if (face != null && be.getFaceState(face).isContainerBus()) {
                        FaceState next = be.getFaceState(face).nextBusMode();
                        applyBusMode(level, pos, be, face, next);
                        buildSnapshot(level, pos);
                        player.displayClientMessage(
                                Component.literal("Storage Bus [" + face.name() + "] -> " + next.name()),
                                true
                        );
                    }
                }
                case "SET_BUS_MODE" -> {
                    if (face != null && be.getFaceState(face).isContainerBus()) {
                        FaceState target;
                        try {
                            target = FaceState.valueOf(payload.extra());
                        } catch (IllegalArgumentException ignored) {
                            return;
                        }
                        if (!target.isContainerBus()) {
                            return;
                        }
                        applyBusMode(level, pos, be, face, target);
                        logForPos(level, pos, DeadlockIssue.Severity.INFO, "CONFIG",
                                String.format(Locale.ROOT, "Bus (%d,%d,%d) %s -> %s", pos.getX(), pos.getY(), pos.getZ(), face.name(), target.name()));
                        PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
                    }
                }
                case "SET_BUS_PRIORITY" -> {
                    if (face != null && be.getFaceState(face).isContainerBus()) {
                        int delta;
                        try {
                            delta = Integer.parseInt(payload.extra());
                        } catch (NumberFormatException ignored) {
                            return;
                        }
                        int next = be.adjustPortPriority(face, delta);
                        logForPos(level, pos, DeadlockIssue.Severity.INFO, "CONFIG",
                                String.format(Locale.ROOT, "Bus (%d,%d,%d) %s priority -> %d", pos.getX(), pos.getY(), pos.getZ(), face.name(), next));
                        PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
                    }
                }
                case "UPGRADE_FROM_INVENTORY" -> {
                    int maxWanted = 1;
                    try {
                        maxWanted = Math.max(1, Math.min(5, Integer.parseInt(payload.extra())));
                    } catch (NumberFormatException ignored) {
                    }
                    int applied = applyUpgradesFromInventory(player, be, face, maxWanted);
                    if (applied > 0) {
                        String targetLabel = face != null ? "Bus " + face.name() : "Pipe";
                        logForPos(level, pos, DeadlockIssue.Severity.INFO, "UPGRADE",
                                String.format(Locale.ROOT, "%s (%d,%d,%d) +%d upgrade(s)", targetLabel, pos.getX(), pos.getY(), pos.getZ(), applied));
                    }
                    PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
                }
                case "RETRIEVE_UPGRADE" -> {
                    boolean all = "ALL".equalsIgnoreCase(payload.extra());
                    int removed = face != null
                            ? be.removePortUpgrades(face, all ? PortAttributes.MAX_LEVEL : 1)
                            : be.removePipeUpgrades(all ? PipeAttributes.MAX_LEVEL : 1);
                    if (removed > 0) {
                        ItemStack refund = new ItemStack(ModItems.STORAGE_BUS_UPGRADE.get(), removed);
                        if (!player.getInventory().add(refund)) {
                            player.drop(refund, false);
                        }
                        String targetLabel = face != null ? "Bus " + face.name() : "Pipe";
                        player.getInventory().setChanged();
                        player.containerMenu.broadcastChanges();
                        player.inventoryMenu.broadcastChanges();
                        logForPos(level, pos, DeadlockIssue.Severity.INFO, "UPGRADE",
                                String.format(Locale.ROOT, "Retrieved %d upgrade(s) from %s (%d,%d,%d)", removed, targetLabel, pos.getX(), pos.getY(), pos.getZ()));
                    }
                    PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
                }
                case "CLEAR_NETWORK_LOG" -> {
                    String worldKey = level.dimension().location().toString();
                    Set<PipePos> members = EasyPipeNeoForge.NETWORK_MANAGER.getNetworkMembers(
                            worldKey, Mc1211Converters.toPipePos(pos), new Mc1211WorldPort(level));
                    String logKey = computeNetworkLogKey(worldKey, members, Mc1211Converters.toPipePos(pos));
                    LOG_MANAGER.clear(logKey);
                    LOG_MANAGER.log(logKey, DeadlockIssue.Severity.INFO, "SYSTEM", "Log cleared by " + player.getName().getString());
                    PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
                }
                case "REFRESH_PREVIEW" -> PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
                default -> {
                }
            }
        });
    }

    private static void handleStorageBusAction(
            ServerPlayer player,
            ServerLevel level,
            BlockPos pos,
            StorageBusBlockEntity sbBe,
            PipeActionPayload payload
    ) {
        switch (payload.action()) {
            case "INSPECT_NETWORK", "REFRESH_PREVIEW" -> PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            case "INSPECT_NODE" -> {
                PortAttributes attr = sbBe.portAttributes();
                String filterName = sbBe.filterData() != null ? sbBe.filterData().name() : "None";
                player.displayClientMessage(Component.literal(String.format(
                        Locale.ROOT,
                        "Storage Bus %s | RS:%s | Filter:%s | Lv.%d/%d | %dt | Batch %d | Prio %d",
                        sbBe.mode().name(), sbBe.redstoneMode().name(), filterName,
                        attr.level(), PortAttributes.MAX_LEVEL,
                        attr.transferIntervalTicks(), attr.maxTransferCount(), attr.priority()
                )), true);
            }
            case "TOGGLE_BUS" -> {
                FaceState next = sbBe.mode().nextBusMode();
                sbBe.setMode(next);
                EasyPipeNeoForge.NETWORK_MANAGER.markDirty(
                        level.dimension().location().toString(),
                        Mc1211Converters.toPipePos(pos),
                        new Mc1211WorldPort(level)
                );
                PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            }
            case "SET_BUS_MODE" -> {
                FaceState target;
                try {
                    target = FaceState.valueOf(payload.extra());
                } catch (IllegalArgumentException ignored) {
                    return;
                }
                if (!target.isContainerBus()) {
                    return;
                }
                sbBe.setMode(target);
                EasyPipeNeoForge.NETWORK_MANAGER.markDirty(
                        level.dimension().location().toString(),
                        Mc1211Converters.toPipePos(pos),
                        new Mc1211WorldPort(level)
                );
                logForPos(level, pos, DeadlockIssue.Severity.INFO, "CONFIG",
                        String.format(Locale.ROOT, "Storage Bus (%d,%d,%d) -> %s", pos.getX(), pos.getY(), pos.getZ(), target.name()));
                PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            }
            case "SET_BUS_PRIORITY" -> {
                int delta;
                try {
                    delta = Integer.parseInt(payload.extra());
                } catch (NumberFormatException ignored) {
                    return;
                }
                int next = sbBe.adjustPriority(delta);
                logForPos(level, pos, DeadlockIssue.Severity.INFO, "CONFIG",
                        String.format(Locale.ROOT, "Storage Bus (%d,%d,%d) priority -> %d", pos.getX(), pos.getY(), pos.getZ(), next));
                PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            }
            case "CYCLE_REDSTONE_MODE" -> {
                RedstoneMode next = sbBe.redstoneMode().next();
                sbBe.setRedstoneMode(next);
                logForPos(level, pos, DeadlockIssue.Severity.INFO, "CONFIG",
                        String.format(Locale.ROOT, "Storage Bus (%d,%d,%d) redstone -> %s", pos.getX(), pos.getY(), pos.getZ(), next.name()));
                PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            }
            case "INSTALL_FILTER_FROM_INVENTORY" -> {
                ItemStack found = findConfiguredFilterCard(player);
                if (found.isEmpty()) {
                    player.displayClientMessage(Component.literal("§cNo configured Filter Card found in your inventory."), true);
                    PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
                    return;
                }
                FilterCardData data = found.get(ModDataComponents.FILTER_DATA.get());
                if (data == null) {
                    return;
                }
                FilterCardData prev = sbBe.filterData();
                sbBe.setFilterData(data);
                found.shrink(1);
                if (prev != null) {
                    ItemStack oldCard = new ItemStack(ModItems.FILTER_CARD.get(), 1);
                    oldCard.set(ModDataComponents.FILTER_DATA.get(), prev);
                    if (!player.getInventory().add(oldCard)) {
                        player.drop(oldCard, false);
                    }
                }
                player.getInventory().setChanged();
                player.containerMenu.broadcastChanges();
                player.inventoryMenu.broadcastChanges();
                playCardTing(player);
                logForPos(level, pos, DeadlockIssue.Severity.INFO, "FILTER",
                        String.format(Locale.ROOT, "Installed Filter Card '%s' on Storage Bus (%d,%d,%d)", data.name(), pos.getX(), pos.getY(), pos.getZ()));
                PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            }
            case "EJECT_FILTER_CARD" -> {
                FilterCardData prev = sbBe.filterData();
                if (prev != null) {
                    sbBe.setFilterData(null);
                    ItemStack oldCard = new ItemStack(ModItems.FILTER_CARD.get(), 1);
                    oldCard.set(ModDataComponents.FILTER_DATA.get(), prev);
                    if (!player.getInventory().add(oldCard)) {
                        player.drop(oldCard, false);
                    }
                    player.getInventory().setChanged();
                    player.containerMenu.broadcastChanges();
                    player.inventoryMenu.broadcastChanges();
                    level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6F, 1.0F);
                    logForPos(level, pos, DeadlockIssue.Severity.INFO, "FILTER",
                            String.format(Locale.ROOT, "Ejected Filter Card '%s' from Storage Bus (%d,%d,%d)", prev.name(), pos.getX(), pos.getY(), pos.getZ()));
                }
                PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            }
            case "UPGRADE_FROM_INVENTORY" -> {
                int maxWanted = 1;
                try {
                    maxWanted = Math.max(1, Math.min(5, Integer.parseInt(payload.extra())));
                } catch (NumberFormatException ignored) {
                }
                int applied = 0;
                for (int i = 0; i < maxWanted; i++) {
                    ItemStack src = findUpgradeStack(player);
                    if (src.isEmpty() || !sbBe.tryUpgrade(1)) {
                        break;
                    }
                    src.shrink(1);
                    applied++;
                }
                if (applied > 0) {
                    player.getInventory().setChanged();
                    player.containerMenu.broadcastChanges();
                    player.inventoryMenu.broadcastChanges();
                    logForPos(level, pos, DeadlockIssue.Severity.INFO, "UPGRADE",
                            String.format(Locale.ROOT, "Storage Bus (%d,%d,%d) +%d upgrade(s)", pos.getX(), pos.getY(), pos.getZ(), applied));
                }
                PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            }
            case "RETRIEVE_UPGRADE" -> {
                boolean all = "ALL".equalsIgnoreCase(payload.extra());
                int removed = sbBe.removeUpgrades(all ? PortAttributes.MAX_LEVEL : 1);
                if (removed > 0) {
                    ItemStack refund = new ItemStack(ModItems.STORAGE_BUS_UPGRADE.get(), removed);
                    if (!player.getInventory().add(refund)) {
                        player.drop(refund, false);
                    }
                    player.getInventory().setChanged();
                    player.containerMenu.broadcastChanges();
                    player.inventoryMenu.broadcastChanges();
                    logForPos(level, pos, DeadlockIssue.Severity.INFO, "UPGRADE",
                            String.format(Locale.ROOT, "Retrieved %d upgrade(s) from Storage Bus (%d,%d,%d)", removed, pos.getX(), pos.getY(), pos.getZ()));
                }
                PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            }
            case "CLEAR_NETWORK_LOG" -> {
                String worldKey = level.dimension().location().toString();
                Set<PipePos> members = EasyPipeNeoForge.NETWORK_MANAGER.getNetworkMembers(
                        worldKey, Mc1211Converters.toPipePos(pos), new Mc1211WorldPort(level));
                String logKey = computeNetworkLogKey(worldKey, members, Mc1211Converters.toPipePos(pos));
                LOG_MANAGER.clear(logKey);
                LOG_MANAGER.log(logKey, DeadlockIssue.Severity.INFO, "SYSTEM", "Log cleared by " + player.getName().getString());
                PacketDistributor.sendToPlayer(player, buildSnapshot(level, pos));
            }
            default -> {
            }
        }
    }

    private static ItemStack findConfiguredFilterCard(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            ItemStack st = player.getInventory().items.get(i);
            if (!st.isEmpty() && st.is(ModItems.FILTER_CARD.get()) && st.get(ModDataComponents.FILTER_DATA.get()) != null) {
                return st;
            }
        }
        for (int i = 0; i < player.getInventory().offhand.size(); i++) {
            ItemStack st = player.getInventory().offhand.get(i);
            if (!st.isEmpty() && st.is(ModItems.FILTER_CARD.get()) && st.get(ModDataComponents.FILTER_DATA.get()) != null) {
                return st;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void applyBusMode(ServerLevel level, BlockPos pos, PipeBlockEntity be, PipeDir face, FaceState mode) {
        be.setFaceState(face, mode);
        level.setBlock(
                pos,
                level.getBlockState(pos).setValue(EasyPipeBlock.propertyFor(face), FaceStateProperty.fromApi(mode)),
                Block.UPDATE_ALL
        );
        EasyPipeNeoForge.NETWORK_MANAGER.markDirty(
                level.dimension().location().toString(),
                Mc1211Converters.toPipePos(pos),
                new Mc1211WorldPort(level)
        );
    }

    public static void broadcast(ServerLevel level, PipeSyncEvent event) {
        PipeItemStack stack = event.stack() != null ? event.stack() : PipeItemStack.EMPTY;
        BundleSyncPayload payload = new BundleSyncPayload(
                event.type().name(),
                event.bundleId(),
                stack.itemId(),
                stack.count(),
                event.route(),
                event.blocksPerTick(),
                event.startTick(),
                event.returning(),
                event.backpressured()
        );
        PacketDistributor.sendToPlayersInDimension(level, payload);
    }

    public static void sendActionToServer(String action, BlockPos pos, PipeDir face) {
        PacketDistributor.sendToServer(new PipeActionPayload(action, pos, face != null ? face.name() : "", ""));
    }

    private static int applyUpgradesFromInventory(ServerPlayer player, PipeBlockEntity be, PipeDir face, int maxWanted) {
        int applied = 0;
        for (int i = 0; i < maxWanted; i++) {
            ItemStack sourceStack = findUpgradeStack(player);
            if (sourceStack.isEmpty()) {
                break;
            }
            boolean ok = face != null ? be.tryUpgradePort(face, 1) : be.tryUpgradePipe(1);
            if (!ok) {
                break;
            }
            // ALWAYS consume 1 real item from inventory (even in Creative) so MAX -> TAKE ALL can never dupe upgrades.
            sourceStack.shrink(1);
            applied++;
        }
        if (applied > 0) {
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
            player.inventoryMenu.broadcastChanges();
        }
        return applied;
    }

    private static ItemStack findUpgradeStack(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            ItemStack st = player.getInventory().items.get(i);
            if (!st.isEmpty() && st.is(ModItems.STORAGE_BUS_UPGRADE.get())) {
                return st;
            }
        }
        for (int i = 0; i < player.getInventory().offhand.size(); i++) {
            ItemStack st = player.getInventory().offhand.get(i);
            if (!st.isEmpty() && st.is(ModItems.STORAGE_BUS_UPGRADE.get())) {
                return st;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void logForPos(ServerLevel level, BlockPos pos, DeadlockIssue.Severity severity, String source, String message) {
        String worldKey = level.dimension().location().toString();
        PipePos p = Mc1211Converters.toPipePos(pos);
        Set<PipePos> members = EasyPipeNeoForge.NETWORK_MANAGER.getNetworkMembers(worldKey, p, new Mc1211WorldPort(level));
        LOG_MANAGER.log(computeNetworkLogKey(worldKey, members, p), severity, source, message);
    }

    private static String computeNetworkLogKey(String worldKey, Set<PipePos> members, PipePos fallback) {
        PipePos min = fallback;
        for (PipePos p : members) {
            if (p.x() < min.x() || (p.x() == min.x() && (p.y() < min.y() || (p.y() == min.y() && p.z() < min.z())))) {
                min = p;
            }
        }
        return worldKey + "@" + min.x() + "," + min.y() + "," + min.z();
    }

    public static void sendSetBusMode(BlockPos pos, PipeDir face, FaceState mode) {
        PacketDistributor.sendToServer(new PipeActionPayload("SET_BUS_MODE", pos, face.name(), mode.name()));
    }

    public static void sendAdjustBusPriority(BlockPos pos, PipeDir face, int delta) {
        PacketDistributor.sendToServer(new PipeActionPayload("SET_BUS_PRIORITY", pos, face.name(), Integer.toString(delta)));
    }

    public static void sendUpgradeFromInventory(BlockPos pos, PipeDir face, int maxCount) {
        PacketDistributor.sendToServer(new PipeActionPayload("UPGRADE_FROM_INVENTORY", pos, face != null ? face.name() : "", Integer.toString(maxCount)));
    }

    public static void sendRetrieveUpgrade(BlockPos pos, PipeDir face, boolean all) {
        PacketDistributor.sendToServer(new PipeActionPayload("RETRIEVE_UPGRADE", pos, face != null ? face.name() : "", all ? "ALL" : "ONE"));
    }

    public static void sendCycleRedstoneMode(BlockPos pos) {
        PacketDistributor.sendToServer(new PipeActionPayload("CYCLE_REDSTONE_MODE", pos, "", ""));
    }

    public static void sendInstallFilterFromInventory(BlockPos pos) {
        PacketDistributor.sendToServer(new PipeActionPayload("INSTALL_FILTER_FROM_INVENTORY", pos, "", ""));
    }

    public static void sendEjectFilterCard(BlockPos pos) {
        PacketDistributor.sendToServer(new PipeActionPayload("EJECT_FILTER_CARD", pos, "", ""));
    }

    public static void sendClearNetworkLog(BlockPos pos) {
        PacketDistributor.sendToServer(new PipeActionPayload("CLEAR_NETWORK_LOG", pos, "", ""));
    }

    public record FilterCommitPayload(boolean mainHand, FilterCardData data) implements CustomPacketPayload {
        public static final Type<FilterCommitPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ModInfo.MOD_ID, "commit_filter_card"));
        public static final StreamCodec<FriendlyByteBuf, FilterCommitPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeBoolean(p.mainHand);
                            ModDataComponents.FILTER_STREAM_CODEC.encode(buf, p.data);
                        },
                        buf -> new FilterCommitPayload(
                                buf.readBoolean(),
                                ModDataComponents.FILTER_STREAM_CODEC.decode(buf)
                        )
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static void handleCommitFilterCard(FilterCommitPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            InteractionHand hand = payload.mainHand() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            ItemStack held = player.getItemInHand(hand);
            if (held.is(ModItems.EMPTY_FILTER.get())) {
                held.shrink(1);
                ItemStack card = new ItemStack(ModItems.FILTER_CARD.get(), 1);
                card.set(ModDataComponents.FILTER_DATA.get(), payload.data());
                if (!player.getInventory().add(card)) {
                    player.drop(card, false);
                }
                playCardTing(player);
                player.displayClientMessage(Component.literal("§aCreated Filter Card: §f" + payload.data().name()), true);
            } else if (held.is(ModItems.FILTER_CARD.get())) {
                held.set(ModDataComponents.FILTER_DATA.get(), payload.data());
                playCardTing(player);
                player.displayClientMessage(Component.literal("§bUpdated Filter Card: §f" + payload.data().name()), true);
            }
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
            player.inventoryMenu.broadcastChanges();
        });
    }

    private static void playCardTing(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7F, 1.35F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.5F);
    }

    public static void sendCommitFilterCard(InteractionHand hand, FilterCardData data) {
        PacketDistributor.sendToServer(new FilterCommitPayload(hand == InteractionHand.MAIN_HAND, data));
    }

    public static void sendRefreshPreview(BlockPos pos) {
        PacketDistributor.sendToServer(new PipeActionPayload("REFRESH_PREVIEW", pos, "", ""));
    }
}
