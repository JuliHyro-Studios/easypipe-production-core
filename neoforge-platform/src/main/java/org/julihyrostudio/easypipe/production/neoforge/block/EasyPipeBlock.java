package org.julihyrostudio.easypipe.production.neoforge.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.Ray3D;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.api.model.PipeTier;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211Converters;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211ShapeHelper;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211WorldPort;
import org.julihyrostudio.easypipe.production.neoforge.EasyPipeNeoForge;
import org.julihyrostudio.easypipe.production.neoforge.network.ModNetwork;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModItems;
import org.julihyrostudio.easypipe.production.shared.hitbox.PipeHitboxResolver;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class EasyPipeBlock extends Block implements EntityBlock {
    public static final EnumProperty<FaceStateProperty> DOWN = EnumProperty.create("down", FaceStateProperty.class);
    public static final EnumProperty<FaceStateProperty> UP = EnumProperty.create("up", FaceStateProperty.class);
    public static final EnumProperty<FaceStateProperty> NORTH = EnumProperty.create("north", FaceStateProperty.class);
    public static final EnumProperty<FaceStateProperty> SOUTH = EnumProperty.create("south", FaceStateProperty.class);
    public static final EnumProperty<FaceStateProperty> WEST = EnumProperty.create("west", FaceStateProperty.class);
    public static final EnumProperty<FaceStateProperty> EAST = EnumProperty.create("east", FaceStateProperty.class);

    private static final PipeDir[] DIRS = PipeDir.values();
    private final PipeTier tier;

    public EasyPipeBlock(PipeTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
        BlockState defaultState = this.stateDefinition.any();
        for (PipeDir dir : DIRS) {
            defaultState = defaultState.setValue(propertyFor(dir), FaceStateProperty.NONE);
        }
        registerDefaultState(defaultState);
    }

    public PipeTier tier() {
        return tier;
    }

    public static EnumProperty<FaceStateProperty> propertyFor(PipeDir dir) {
        return switch (dir) {
            case DOWN -> DOWN;
            case UP -> UP;
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DOWN, UP, NORTH, SOUTH, WEST, EAST);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PipeBlockEntity(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Map<PipeDir, FaceState> faces = new EnumMap<>(PipeDir.class);
        for (PipeDir dir : DIRS) {
            faces.put(dir, state.getValue(propertyFor(dir)).toApi());
        }
        return Mc1211ShapeHelper.buildPipeShape(faces);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && !oldState.is(state.getBlock())) {
            refreshConnections(level, pos);
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide()) {
            refreshConnections(level, pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide() && !state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            // Refund all installed upgrades on both pipe core and all 6 Storage Bus faces
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity be) {
                int refund = be.collectAllUpgrades();
                spawnUpgrades(serverLevel, pos, refund);
            }

            Mc1211WorldPort worldPort = new Mc1211WorldPort(serverLevel);
            String worldKey = serverLevel.dimension().location().toString();
            List<PipeItemStack> dropped = EasyPipeNeoForge.NETWORK_MANAGER.onPipeBroken(
                    worldKey,
                    Mc1211Converters.toPipePos(pos),
                    worldPort,
                    event -> ModNetwork.broadcast(serverLevel, event)
            );
            for (PipeItemStack stack : dropped) {
                worldPort.dropItem(Mc1211Converters.toPipePos(pos), stack);
            }
            super.onRemove(state, level, pos, newState, movedByPiston);
            for (PipeDir dir : DIRS) {
                BlockPos adj = pos.relative(Mc1211Converters.toMcDir(dir));
                if (serverLevel.getBlockState(adj).getBlock() instanceof EasyPipeBlock) {
                    refreshConnections(serverLevel, adj);
                }
            }
            return;
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    private static void spawnUpgrades(ServerLevel level, BlockPos pos, int count) {
        int left = count;
        while (left > 0) {
            int drop = Math.min(16, left);
            left -= drop;
            ItemEntity entity = new ItemEntity(
                    level,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    new ItemStack(ModItems.STORAGE_BUS_UPGRADE.get(), drop)
            );
            level.addFreshEntity(entity);
        }
    }

    private void refreshConnections(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof PipeBlockEntity be)) {
            return;
        }
        BlockState current = level.getBlockState(pos);
        BlockState updated = current;
        boolean changed = false;

        for (PipeDir dir : DIRS) {
            Direction mcDir = Mc1211Converters.toMcDir(dir);
            BlockPos neighborPos = pos.relative(mcDir);
            FaceState existing = be.getFaceState(dir);
            FaceState desired;

            BlockState neighborState = level.getBlockState(neighborPos);
            Block neighborBlock = neighborState.getBlock();
            boolean connectStorageBus = neighborBlock instanceof StorageBusBlock
                    && neighborState.hasProperty(StorageBusBlock.FACING)
                    && neighborState.getValue(StorageBusBlock.FACING) != mcDir.getOpposite();
            if (neighborBlock instanceof EasyPipeBlock
                    || connectStorageBus
                    || level.getBlockEntity(neighborPos) instanceof PipeBlockEntity) {
                desired = FaceState.PIPE;
            } else {
                desired = FaceState.NONE;
            }

            if (existing != desired) {
                if (existing.isContainerBus() && !desired.isContainerBus() && level instanceof ServerLevel serverLevel) {
                    int faceRefund = be.popFaceUpgrades(dir);
                    if (faceRefund > 0) {
                        spawnUpgrades(serverLevel, pos, faceRefund);
                    }
                }
                be.setFaceState(dir, desired);
                updated = updated.setValue(propertyFor(dir), FaceStateProperty.fromApi(desired));
                changed = true;
            }
        }

        if (changed) {
            level.setBlock(pos, updated, Block.UPDATE_ALL);
        }
        if (level instanceof ServerLevel serverLevel) {
            EasyPipeNeoForge.NETWORK_MANAGER.markDirty(
                    serverLevel.dimension().location().toString(),
                    Mc1211Converters.toPipePos(pos),
                    new Mc1211WorldPort(serverLevel)
            );
        }
    }

    public static PipeHitboxResolver.HitResult raycastSubHitbox(Player player, BlockPos pos, PipeBlockEntity be) {
        Vec3 eye = player.getEyePosition();
        Vec3 lookEnd = eye.add(player.getLookAngle().scale(6.0));
        Ray3D localRay = Ray3D.fromSegment(
                eye.x - pos.getX(), eye.y - pos.getY(), eye.z - pos.getZ(),
                lookEnd.x - pos.getX(), lookEnd.y - pos.getY(), lookEnd.z - pos.getZ()
        );
        return PipeHitboxResolver.raycast(localRay, be.allFaceStates());
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult
    ) {
        if (!(level.getBlockEntity(pos) instanceof PipeBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        PipeHitboxResolver.HitResult subHit = raycastSubHitbox(player, pos, be);
        PipeDir targetDir = (subHit != null && !subHit.isCore()) ? subHit.face() : null;

        // Upgrade Storage Bus (when aiming at bus face) OR Pipe segment (when aiming at core/arm)
        if (stack.is(ModItems.STORAGE_BUS_UPGRADE.get())) {
            if (!level.isClientSide()) {
                if (targetDir != null && be.getFaceState(targetDir).isContainerBus()) {
                    if (!be.tryUpgradePort(targetDir, 1)) {
                        player.displayClientMessage(
                                Component.literal("Storage Bus [" + targetDir.name() + "] MAX Lv." + PortAttributes.MAX_LEVEL + "!"),
                                true
                        );
                        return ItemInteractionResult.sidedSuccess(false);
                    }
                    if (!player.isCreative()) {
                        stack.shrink(1);
                    }
                    PortAttributes attr = be.getPortAttributes(targetDir);
                    player.displayClientMessage(Component.literal(String.format(
                            Locale.ROOT,
                            "Storage Bus [%s] Lv.%d/%d | %dt | Batch %d | Prio %d",
                            targetDir.name(), attr.level(), PortAttributes.MAX_LEVEL,
                            attr.transferIntervalTicks(), attr.maxTransferCount(), attr.priority()
                    )), true);
                } else {
                    if (!be.tryUpgradePipe(1)) {
                        player.displayClientMessage(
                                Component.literal("Pipe MAX Lv." + PipeAttributes.MAX_LEVEL + "!"),
                                true
                        );
                        return ItemInteractionResult.sidedSuccess(false);
                    }
                    if (!player.isCreative()) {
                        stack.shrink(1);
                    }
                    PipeAttributes pAttr = be.getPipeAttributes();
                    player.displayClientMessage(Component.literal(String.format(
                            Locale.ROOT,
                            "Pipe Lv.%d/%d | %.2f b/t | Bundle %d",
                            pAttr.level(), PipeAttributes.MAX_LEVEL,
                            pAttr.blocksPerTick(), pAttr.maxBundleSize()
                    )), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        // Shift + Right-Click fallback (for toggling bus face)
        if (player.isShiftKeyDown()) {
            PipeDir busDir = targetDir != null ? targetDir : Mc1211Converters.toPipeDir(hitResult.getDirection());
            FaceState current = be.getFaceState(busDir);
            if (!current.isContainerBus()) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide()) {
                FaceState next = current.nextBusMode();
                be.setFaceState(busDir, next);
                level.setBlock(pos, state.setValue(propertyFor(busDir), FaceStateProperty.fromApi(next)), Block.UPDATE_ALL);
                if (level instanceof ServerLevel serverLevel) {
                    EasyPipeNeoForge.NETWORK_MANAGER.markDirty(
                            serverLevel.dimension().location().toString(),
                            Mc1211Converters.toPipePos(pos),
                            new Mc1211WorldPort(serverLevel)
                    );
                }
                player.displayClientMessage(
                        Component.literal("Storage Bus [" + busDir.name() + "] -> " + next.name()),
                        true
                );
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
