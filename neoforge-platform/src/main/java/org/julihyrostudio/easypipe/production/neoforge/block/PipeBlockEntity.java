package org.julihyrostudio.easypipe.production.neoforge.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.model.PipeTier;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211Converters;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211WorldPort;
import org.julihyrostudio.easypipe.production.neoforge.EasyPipeNeoForge;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModBlockEntities;

import java.util.EnumMap;
import java.util.Map;

public final class PipeBlockEntity extends BlockEntity implements Mc1211WorldPort.PipeNodeAccess {
    private PipeAttributes pipeAttributes;
    private int pipeUpgrades = 0;

    private final Map<PipeDir, FaceState> faceStates = new EnumMap<>(PipeDir.class);
    private final Map<PipeDir, PortAttributes> portAttributes = new EnumMap<>(PipeDir.class);
    private final Map<PipeDir, Integer> busUpgrades = new EnumMap<>(PipeDir.class);

    public PipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PIPE.get(), pos, state);
        PipeTier tier = (state.getBlock() instanceof EasyPipeBlock pipeBlock) ? pipeBlock.tier() : PipeTier.COPPER;
        this.pipeAttributes = tier.pipeAttributes();
        for (PipeDir dir : PipeDir.values()) {
            faceStates.put(dir, FaceState.NONE);
            portAttributes.put(dir, tier.defaultPortAttributes());
            busUpgrades.put(dir, 0);
        }
    }

    @Override
    public PipeAttributes getPipeAttributes() {
        return pipeAttributes;
    }

    public int getPipeUpgrades() {
        return pipeUpgrades;
    }

    public boolean tryUpgradePipe(int levels) {
        if (!pipeAttributes.canUpgrade()) {
            return false;
        }
        int before = pipeAttributes.level();
        pipeAttributes = pipeAttributes.upgraded(levels);
        int applied = pipeAttributes.level() - before;
        if (applied <= 0) {
            return false;
        }
        pipeUpgrades += applied;
        syncToClient();
        return true;
    }

    @Override
    public FaceState getFaceState(PipeDir dir) {
        return faceStates.getOrDefault(dir, FaceState.NONE);
    }

    public void setFaceState(PipeDir dir, FaceState state) {
        faceStates.put(dir, state);
        syncToClient();
    }

    @Override
    public PortAttributes getPortAttributes(PipeDir dir) {
        return portAttributes.getOrDefault(dir, PortAttributes.DEFAULT_BUS);
    }

    public int getBusUpgrades(PipeDir dir) {
        return busUpgrades.getOrDefault(dir, 0);
    }

    public boolean tryUpgradePort(PipeDir dir, int levels) {
        PortAttributes current = getPortAttributes(dir);
        if (!current.canUpgrade()) {
            return false;
        }
        int before = current.level();
        PortAttributes updated = current.upgraded(levels);
        int applied = updated.level() - before;
        if (applied <= 0) {
            return false;
        }
        portAttributes.put(dir, updated);
        busUpgrades.put(dir, getBusUpgrades(dir) + applied);
        syncToClient();
        return true;
    }

    public int popFaceUpgrades(PipeDir dir) {
        int count = getBusUpgrades(dir);
        if (count > 0) {
            busUpgrades.put(dir, 0);
            PipeTier tier = (getBlockState().getBlock() instanceof EasyPipeBlock pipeBlock) ? pipeBlock.tier() : PipeTier.COPPER;
            portAttributes.put(dir, tier.defaultPortAttributes());
            syncToClient();
        }
        return count;
    }

    public int removePipeUpgrades(int count) {
        if (count <= 0 || pipeUpgrades <= 0) {
            return 0;
        }
        int removed = Math.min(count, pipeUpgrades);
        int remaining = pipeUpgrades - removed;
        PipeTier tier = (getBlockState().getBlock() instanceof EasyPipeBlock pipeBlock) ? pipeBlock.tier() : PipeTier.COPPER;
        PipeAttributes rebuilt = tier.pipeAttributes();
        if (remaining > 0) {
            rebuilt = rebuilt.upgraded(remaining);
        }
        pipeAttributes = rebuilt;
        pipeUpgrades = remaining;
        syncToClient();
        return removed;
    }

    public int removePortUpgrades(PipeDir dir, int count) {
        int installed = getBusUpgrades(dir);
        if (count <= 0 || installed <= 0) {
            return 0;
        }
        int removed = Math.min(count, installed);
        int remaining = installed - removed;
        int currentPrio = getPortAttributes(dir).priority();
        PipeTier tier = (getBlockState().getBlock() instanceof EasyPipeBlock pipeBlock) ? pipeBlock.tier() : PipeTier.COPPER;
        PortAttributes rebuilt = tier.defaultPortAttributes();
        if (remaining > 0) {
            rebuilt = rebuilt.upgraded(remaining);
        }
        portAttributes.put(dir, new PortAttributes(rebuilt.level(), rebuilt.transferIntervalTicks(), rebuilt.maxTransferCount(), currentPrio));
        busUpgrades.put(dir, remaining);
        syncToClient();
        return removed;
    }

    public int adjustPortPriority(PipeDir dir, int delta) {
        PortAttributes cur = getPortAttributes(dir);
        int nextPrio = Math.max(-10, Math.min(10, cur.priority() + delta));
        if (nextPrio != cur.priority()) {
            portAttributes.put(dir, new PortAttributes(cur.level(), cur.transferIntervalTicks(), cur.maxTransferCount(), nextPrio));
            syncToClient();
        }
        return nextPrio;
    }

    public int collectAllUpgrades() {
        int total = pipeUpgrades;
        for (PipeDir dir : PipeDir.values()) {
            total += getBusUpgrades(dir);
        }
        return total;
    }

    public Map<PipeDir, FaceState> allFaceStates() {
        return Map.copyOf(faceStates);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            EasyPipeNeoForge.NETWORK_MANAGER.markDirty(
                    serverLevel.dimension().location().toString(),
                    Mc1211Converters.toPipePos(worldPosition),
                    new Mc1211WorldPort(serverLevel)
            );
        }
    }

    private void syncToClient() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState st = getBlockState();
            level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);

        CompoundTag pipeTag = new CompoundTag();
        pipeTag.putString("id", pipeAttributes.id());
        pipeTag.putInt("tier", pipeAttributes.tier());
        pipeTag.putInt("level", pipeAttributes.level());
        pipeTag.putDouble("speed", pipeAttributes.blocksPerTick());
        pipeTag.putInt("bundle", pipeAttributes.maxBundleSize());
        pipeTag.putInt("upgrades", pipeUpgrades);
        tag.put("Pipe", pipeTag);

        CompoundTag facesTag = new CompoundTag();
        for (PipeDir dir : PipeDir.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("state", getFaceState(dir).name());
            PortAttributes attr = getPortAttributes(dir);
            entry.putInt("level", attr.level());
            entry.putInt("interval", attr.transferIntervalTicks());
            entry.putInt("batch", attr.maxTransferCount());
            entry.putInt("priority", attr.priority());
            entry.putInt("upgrades", getBusUpgrades(dir));
            facesTag.put(dir.serializedName(), entry);
        }
        tag.put("Faces", facesTag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);

        if (tag.contains("Pipe")) {
            CompoundTag pipeTag = tag.getCompound("Pipe");
            String id = pipeTag.getString("id");
            int tier = Math.max(1, pipeTag.getInt("tier"));
            int level = Math.max(1, Math.min(PipeAttributes.MAX_LEVEL, pipeTag.getInt("level")));
            double speed = Math.max(0.01, pipeTag.getDouble("speed"));
            int bundle = Math.max(1, pipeTag.getInt("bundle"));
            if (!id.isBlank()) {
                this.pipeAttributes = new PipeAttributes(id, tier, level, speed, bundle);
            }
            this.pipeUpgrades = Math.max(0, pipeTag.getInt("upgrades"));
        }

        if (!tag.contains("Faces")) {
            return;
        }
        CompoundTag facesTag = tag.getCompound("Faces");
        for (PipeDir dir : PipeDir.values()) {
            if (!facesTag.contains(dir.serializedName())) {
                continue;
            }
            CompoundTag entry = facesTag.getCompound(dir.serializedName());
            try {
                faceStates.put(dir, FaceState.valueOf(entry.getString("state")));
            } catch (IllegalArgumentException ignored) {
                faceStates.put(dir, FaceState.NONE);
            }
            int level = Math.max(1, Math.min(PortAttributes.MAX_LEVEL, entry.getInt("level")));
            int interval = Math.max(1, entry.getInt("interval"));
            int batch = Math.max(1, entry.getInt("batch"));
            int priority = entry.getInt("priority");
            portAttributes.put(dir, new PortAttributes(level, interval, batch, priority));
            busUpgrades.put(dir, Math.max(0, entry.getInt("upgrades")));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            loadAdditional(tag, registries);
        }
    }
}
