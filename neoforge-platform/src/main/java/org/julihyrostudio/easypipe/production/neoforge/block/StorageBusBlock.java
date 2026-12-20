package org.julihyrostudio.easypipe.production.neoforge.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.bus.RedstoneMode;
import org.julihyrostudio.easypipe.production.api.filter.FilterCardData;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211Converters;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211WorldPort;
import org.julihyrostudio.easypipe.production.neoforge.EasyPipeNeoForge;
import org.julihyrostudio.easypipe.production.neoforge.network.ModNetwork;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModDataComponents;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModItems;

import java.util.List;
import java.util.Locale;

/**
 * Independent Storage Bus Block & Pass-Through Pipe Node:
 *  - Stands as a slim plate against a container when alone.
 *  - Auto-grows connecting arms toward any adjacent EasyPipeBlock OR StorageBusBlock (on any face except FACING),
 *    so items can route straight THROUGH a Storage Bus to keep going down the line!
 *  - Right-click with a Filter Card to plug it in (*ting!*); empty-hand Shift+Right-Click pops the card or cycles mode;
 *    normal empty-hand Right-Click cycles RedstoneMode.
 *  - Drops installed Filter Card, Upgrades, and any in-transit bundles when broken.
 */
public final class StorageBusBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty ARM_DOWN = BooleanProperty.create("arm_down");
    public static final BooleanProperty ARM_UP = BooleanProperty.create("arm_up");
    public static final BooleanProperty ARM_NORTH = BooleanProperty.create("arm_north");
    public static final BooleanProperty ARM_SOUTH = BooleanProperty.create("arm_south");
    public static final BooleanProperty ARM_WEST = BooleanProperty.create("arm_west");
    public static final BooleanProperty ARM_EAST = BooleanProperty.create("arm_east");

    private static final VoxelShape PLATE_NORTH = Block.box(3.0, 3.0, 0.0, 13.0, 13.0, 3.0);
    private static final VoxelShape PLATE_SOUTH = Block.box(3.0, 3.0, 13.0, 13.0, 13.0, 16.0);
    private static final VoxelShape PLATE_WEST = Block.box(0.0, 3.0, 3.0, 3.0, 13.0, 13.0);
    private static final VoxelShape PLATE_EAST = Block.box(13.0, 3.0, 3.0, 16.0, 13.0, 13.0);
    private static final VoxelShape PLATE_UP = Block.box(3.0, 13.0, 3.0, 13.0, 16.0, 13.0);
    private static final VoxelShape PLATE_DOWN = Block.box(3.0, 0.0, 3.0, 13.0, 3.0, 13.0);

    private static final VoxelShape CORE_SHAPE = Block.box(5.0, 5.0, 5.0, 11.0, 11.0, 11.0);
    private static final VoxelShape ARM_SHAPE_DOWN = Block.box(5.0, 0.0, 5.0, 11.0, 8.0, 11.0);
    private static final VoxelShape ARM_SHAPE_UP = Block.box(5.0, 8.0, 5.0, 11.0, 16.0, 11.0);
    private static final VoxelShape ARM_SHAPE_NORTH = Block.box(5.0, 5.0, 0.0, 11.0, 11.0, 8.0);
    private static final VoxelShape ARM_SHAPE_SOUTH = Block.box(5.0, 5.0, 8.0, 11.0, 11.0, 16.0);
    private static final VoxelShape ARM_SHAPE_WEST = Block.box(0.0, 5.0, 5.0, 8.0, 11.0, 11.0);
    private static final VoxelShape ARM_SHAPE_EAST = Block.box(8.0, 5.0, 5.0, 16.0, 11.0, 11.0);

    public StorageBusBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(ARM_DOWN, false)
                .setValue(ARM_UP, false)
                .setValue(ARM_NORTH, false)
                .setValue(ARM_SOUTH, false)
                .setValue(ARM_WEST, false)
                .setValue(ARM_EAST, false));
    }

    public static BooleanProperty armProperty(Direction dir) {
        return switch (dir) {
            case DOWN -> ARM_DOWN;
            case UP -> ARM_UP;
            case NORTH -> ARM_NORTH;
            case SOUTH -> ARM_SOUTH;
            case WEST -> ARM_WEST;
            case EAST -> ARM_EAST;
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ARM_DOWN, ARM_UP, ARM_NORTH, ARM_SOUTH, ARM_WEST, ARM_EAST);
    }

    private BlockState computeArms(Level level, BlockPos pos, BlockState state) {
        Direction facing = state.getValue(FACING);
        BlockState next = state;
        for (Direction dir : Direction.values()) {
            boolean connected = false;
            if (dir != facing) {
                BlockPos adjPos = pos.relative(dir);
                BlockState adjState = level.getBlockState(adjPos);
                Block adjBlock = adjState.getBlock();
                if (adjBlock instanceof EasyPipeBlock) {
                    connected = true;
                } else if (adjBlock instanceof StorageBusBlock && adjState.getValue(FACING) != dir.getOpposite()) {
                    connected = true;
                }
            }
            next = next.setValue(armProperty(dir), connected);
        }
        return next;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getClickedFace().getOpposite();
        BlockState base = defaultBlockState().setValue(FACING, facing);
        return computeArms(ctx.getLevel(), ctx.getClickedPos(), base);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !oldState.is(state.getBlock())) {
            BlockState updated = computeArms(level, pos, state);
            if (!updated.equals(state)) {
                level.setBlock(pos, updated, Block.UPDATE_ALL);
            }
            level.updateNeighborsAt(pos, this);
            if (level instanceof ServerLevel serverLevel) {
                EasyPipeNeoForge.NETWORK_MANAGER.markDirty(
                        serverLevel.dimension().location().toString(),
                        Mc1211Converters.toPipePos(pos),
                        new Mc1211WorldPort(serverLevel)
                );
            }
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide) {
            BlockState updated = computeArms(level, pos, state);
            if (!updated.equals(state)) {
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
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = switch (state.getValue(FACING)) {
            case NORTH -> PLATE_NORTH;
            case SOUTH -> PLATE_SOUTH;
            case WEST -> PLATE_WEST;
            case EAST -> PLATE_EAST;
            case UP -> PLATE_UP;
            case DOWN -> PLATE_DOWN;
        };
        boolean anyArm = false;
        for (Direction dir : Direction.values()) {
            if (state.getValue(armProperty(dir))) {
                anyArm = true;
                shape = Shapes.or(shape, switch (dir) {
                    case DOWN -> ARM_SHAPE_DOWN;
                    case UP -> ARM_SHAPE_UP;
                    case NORTH -> ARM_SHAPE_NORTH;
                    case SOUTH -> ARM_SHAPE_SOUTH;
                    case WEST -> ARM_SHAPE_WEST;
                    case EAST -> ARM_SHAPE_EAST;
                });
            }
        }
        if (anyArm) {
            shape = Shapes.or(shape, CORE_SHAPE);
        }
        return shape;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageBusBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hitResult
    ) {
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof StorageBusBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // 1. Plug a Filter Card directly into this Storage Bus!
        if (stack.is(ModItems.FILTER_CARD.get())) {
            FilterCardData data = stack.get(ModDataComponents.FILTER_DATA.get());
            if (data == null) {
                player.displayClientMessage(Component.literal("§cConfigure this Filter Card first (Shift + Right-Click in air)."), true);
                return ItemInteractionResult.SUCCESS;
            }
            FilterCardData prev = be.filterData();
            be.setFilterData(data);
            stack.shrink(1);
            if (prev != null) {
                ItemStack oldCard = new ItemStack(ModItems.FILTER_CARD.get(), 1);
                oldCard.set(ModDataComponents.FILTER_DATA.get(), prev);
                if (!player.getInventory().add(oldCard)) {
                    player.drop(oldCard, false);
                }
            }
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.85F, 1.5F);
            player.displayClientMessage(Component.literal("§aInstalled Filter Card: §f" + data.name() + " §7(" + data.mode().name() + ")"), true);
            return ItemInteractionResult.SUCCESS;
        }

        // 2. Upgrade Storage Bus (Lv.1..5)
        if (stack.is(ModItems.STORAGE_BUS_UPGRADE.get())) {
            if (!be.tryUpgrade(1)) {
                player.displayClientMessage(Component.literal("§eStorage Bus already at MAX Lv." + PortAttributes.MAX_LEVEL), true);
                return ItemInteractionResult.SUCCESS;
            }
            stack.shrink(1);
            level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.7F, 1.3F);
            PortAttributes attr = be.portAttributes();
            player.displayClientMessage(Component.literal(String.format(
                    Locale.ROOT,
                    "§aStorage Bus -> Lv.%d/%d | %dt | Batch %d | Prio %d",
                    attr.level(), PortAttributes.MAX_LEVEL, attr.transferIntervalTicks(), attr.maxTransferCount(), attr.priority()
            )), true);
            return ItemInteractionResult.SUCCESS;
        }

        // 3. Empty hand interactions
        if (stack.isEmpty()) {
            if (player.isShiftKeyDown()) {
                if (be.filterData() != null) {
                    ItemStack ejected = new ItemStack(ModItems.FILTER_CARD.get(), 1);
                    ejected.set(ModDataComponents.FILTER_DATA.get(), be.filterData());
                    be.setFilterData(null);
                    if (!player.getInventory().add(ejected)) {
                        player.drop(ejected, false);
                    }
                    level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6F, 1.0F);
                    player.displayClientMessage(Component.literal("§eRemoved Filter Card from Storage Bus"), true);
                    return ItemInteractionResult.SUCCESS;
                }
                FaceState next = be.mode().nextBusMode();
                be.setMode(next);
                if (level instanceof ServerLevel serverLevel) {
                    EasyPipeNeoForge.NETWORK_MANAGER.markDirty(
                            serverLevel.dimension().location().toString(),
                            Mc1211Converters.toPipePos(pos),
                            new Mc1211WorldPort(serverLevel)
                    );
                }
                player.displayClientMessage(Component.literal("§bStorage Bus -> " + next.name()), true);
                return ItemInteractionResult.SUCCESS;
            }
            RedstoneMode nextRs = be.redstoneMode().next();
            be.setRedstoneMode(nextRs);
            player.displayClientMessage(Component.literal("§eRedstone Mode -> §f" + nextRs.name()
                    + (be.isRedstoneActive() ? " §a(ACTIVE)" : " §c(HOLD)")), true);
            return ItemInteractionResult.SUCCESS;
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            if (level.getBlockEntity(pos) instanceof StorageBusBlockEntity be) {
                if (be.busUpgrades() > 0) {
                    Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            new ItemStack(ModItems.STORAGE_BUS_UPGRADE.get(), be.busUpgrades()));
                }
                if (be.filterData() != null) {
                    ItemStack card = new ItemStack(ModItems.FILTER_CARD.get(), 1);
                    card.set(ModDataComponents.FILTER_DATA.get(), be.filterData());
                    Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, card);
                }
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
            for (Direction dir : Direction.values()) {
                BlockPos adj = pos.relative(dir);
                Block adjBlock = serverLevel.getBlockState(adj).getBlock();
                if (adjBlock instanceof EasyPipeBlock || adjBlock instanceof StorageBusBlock) {
                    EasyPipeNeoForge.NETWORK_MANAGER.markDirty(
                            worldKey,
                            Mc1211Converters.toPipePos(adj),
                            worldPort
                    );
                }
            }
            return;
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
