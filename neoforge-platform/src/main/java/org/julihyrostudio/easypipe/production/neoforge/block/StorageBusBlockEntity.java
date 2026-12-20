package org.julihyrostudio.easypipe.production.neoforge.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.bus.RedstoneMode;
import org.julihyrostudio.easypipe.production.api.filter.FilterCardData;
import org.julihyrostudio.easypipe.production.api.filter.FilterMode;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211Converters;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211WorldPort;
import org.julihyrostudio.easypipe.production.neoforge.EasyPipeNeoForge;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModBlockEntities;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Standalone Storage Bus BlockEntity — acts as a real pass-through PipeNetwork node!
 *  - Owns its own mode (EXPORT / IMPORT / DISABLED), RedstoneMode, FilterCardData, priority, and upgrades (Lv.1..5).
 *  - Reports FaceState.PIPE on every connected arm side so pipes & other Storage Buses can chain straight through it.
 */
public final class StorageBusBlockEntity extends BlockEntity implements Mc1211WorldPort.PipeNodeAccess {
    private static final PipeAttributes BUS_PIPE_ATTRS =
            new PipeAttributes("easypipeproductcore:storage_bus", 1, 1, 0.20, 64);

    private FaceState mode = FaceState.EXPORT;
    private RedstoneMode redstoneMode = RedstoneMode.ALWAYS;
    private FilterCardData filterData = null;
    private PortAttributes portAttributes = PortAttributes.DEFAULT_BUS;
    private int busUpgrades = 0;
    private boolean lastPowered = false;

    public StorageBusBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STORAGE_BUS.get(), pos, state);
    }

    public Direction facingMcDir() {
        BlockState state = getBlockState();
        if (state.hasProperty(StorageBusBlock.FACING)) {
            return state.getValue(StorageBusBlock.FACING);
        }
        return Direction.NORTH;
    }

    public PipeDir facingPipeDir() {
        return Mc1211Converters.toPipeDir(facingMcDir());
    }

    @Override
    public PipeAttributes getPipeAttributes() {
        return BUS_PIPE_ATTRS;
    }

    @Override
    public FaceState getFaceState(PipeDir dir) {
        if (dir == facingPipeDir()) {
            return mode;
        }
        BlockState state = getBlockState();
        Direction mcDir = Mc1211Converters.toMcDir(dir);
        if (state.hasProperty(StorageBusBlock.armProperty(mcDir))
                && state.getValue(StorageBusBlock.armProperty(mcDir))) {
            return FaceState.PIPE;
        }
        return FaceState.NONE;
    }

    @Override
    public PortAttributes getPortAttributes(PipeDir dir) {
        return dir == facingPipeDir() ? portAttributes : PortAttributes.DEFAULT_BUS;
    }

    @Override
    public boolean isPortActive(PipeDir dir) {
        return dir == facingPipeDir() && isRedstoneActive();
    }

    @Override
    public boolean acceptsItem(PipeDir dir, PipeItemStack stack) {
        if (dir != facingPipeDir() || filterData == null || stack == null || stack.isEmpty()) {
            return true;
        }
        return filterData.matches(stack.itemId(), Set.of());
    }

    public FaceState mode() {
        return mode;
    }

    public void setMode(FaceState mode) {
        if (mode != null && mode.isContainerBus()) {
            this.mode = mode;
            syncToClient();
            notifyNetworkDirty();
        }
    }

    public RedstoneMode redstoneMode() {
        return redstoneMode;
    }

    public void setRedstoneMode(RedstoneMode redstoneMode) {
        if (redstoneMode != null) {
            this.redstoneMode = redstoneMode;
            syncToClient();
            notifyNetworkDirty();
        }
    }

    public boolean isRedstoneActive() {
        if (level == null) {
            return true;
        }
        boolean powered = level.hasNeighborSignal(worldPosition);
        boolean rising = powered && !lastPowered;
        lastPowered = powered;
        return redstoneMode.isActive(powered, rising);
    }

    public FilterCardData filterData() {
        return filterData;
    }

    public void setFilterData(FilterCardData filterData) {
        this.filterData = filterData;
        syncToClient();
        notifyNetworkDirty();
    }

    public PortAttributes portAttributes() {
        return portAttributes;
    }

    public int busUpgrades() {
        return busUpgrades;
    }

    public boolean tryUpgrade(int levels) {
        if (!portAttributes.canUpgrade()) {
            return false;
        }
        int before = portAttributes.level();
        portAttributes = portAttributes.upgraded(levels);
        int applied = portAttributes.level() - before;
        if (applied <= 0) {
            return false;
        }
        busUpgrades += applied;
        syncToClient();
        return true;
    }

    public int removeUpgrades(int count) {
        if (count <= 0 || busUpgrades <= 0) {
            return 0;
        }
        int removed = Math.min(count, busUpgrades);
        int remaining = busUpgrades - removed;
        int prio = portAttributes.priority();
        PortAttributes rebuilt = PortAttributes.DEFAULT_BUS;
        if (remaining > 0) {
            rebuilt = rebuilt.upgraded(remaining);
        }
        portAttributes = new PortAttributes(rebuilt.level(), rebuilt.transferIntervalTicks(), rebuilt.maxTransferCount(), prio);
        busUpgrades = remaining;
        syncToClient();
        return removed;
    }

    public int adjustPriority(int delta) {
        int next = Math.max(-10, Math.min(10, portAttributes.priority() + delta));
        if (next != portAttributes.priority()) {
            portAttributes = new PortAttributes(
                    portAttributes.level(), portAttributes.transferIntervalTicks(), portAttributes.maxTransferCount(), next
            );
            syncToClient();
        }
        return next;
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

    private void notifyNetworkDirty() {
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
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("Mode", mode.name());
        tag.putString("RedstoneMode", redstoneMode.name());
        tag.putInt("BusUpgrades", busUpgrades);
        tag.putInt("Level", portAttributes.level());
        tag.putInt("Interval", portAttributes.transferIntervalTicks());
        tag.putInt("Batch", portAttributes.maxTransferCount());
        tag.putInt("Priority", portAttributes.priority());
        if (filterData != null) {
            CompoundTag ft = new CompoundTag();
            ft.putString("Name", filterData.name());
            ft.putString("FilterMode", filterData.mode().name());
            ft.putBoolean("MatchTags", filterData.matchTags());
            ListTag items = new ListTag();
            for (String id : filterData.itemIds()) {
                items.add(StringTag.valueOf(id));
            }
            ft.put("Items", items);
            tag.put("Filter", ft);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        try {
            FaceState loaded = FaceState.valueOf(tag.getString("Mode"));
            mode = loaded.isContainerBus() ? loaded : FaceState.EXPORT;
        } catch (IllegalArgumentException ignored) {
            mode = FaceState.EXPORT;
        }
        try {
            redstoneMode = RedstoneMode.valueOf(tag.getString("RedstoneMode"));
        } catch (IllegalArgumentException ignored) {
            redstoneMode = RedstoneMode.ALWAYS;
        }
        busUpgrades = Math.max(0, tag.getInt("BusUpgrades"));
        portAttributes = new PortAttributes(
                Math.max(1, tag.getInt("Level")),
                Math.max(1, tag.getInt("Interval")),
                Math.max(1, tag.getInt("Batch")),
                tag.getInt("Priority")
        );
        if (tag.contains("Filter", Tag.TAG_COMPOUND)) {
            CompoundTag ft = tag.getCompound("Filter");
            FilterMode fMode;
            try {
                fMode = FilterMode.valueOf(ft.getString("FilterMode"));
            } catch (IllegalArgumentException ignored) {
                fMode = FilterMode.WHITELIST;
            }
            List<String> items = new ArrayList<>();
            if (ft.contains("Items", Tag.TAG_LIST)) {
                ListTag il = ft.getList("Items", Tag.TAG_STRING);
                for (int i = 0; i < il.size(); i++) {
                    items.add(il.getString(i));
                }
            }
            filterData = new FilterCardData(ft.getString("Name"), fMode, ft.getBoolean("MatchTags"), items);
        } else {
            filterData = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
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
