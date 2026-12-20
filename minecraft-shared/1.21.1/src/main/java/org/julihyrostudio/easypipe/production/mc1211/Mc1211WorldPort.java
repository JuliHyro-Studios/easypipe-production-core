package org.julihyrostudio.easypipe.production.mc1211;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;
import org.julihyrostudio.easypipe.production.api.port.ChunkTicketPort;
import org.julihyrostudio.easypipe.production.api.port.ItemContainerPort;
import org.julihyrostudio.easypipe.production.api.port.McWorldPort;
import org.julihyrostudio.easypipe.production.shared.registry.ContainerPortResolver;

import java.util.Optional;

public final class Mc1211WorldPort implements McWorldPort {
    public interface PipeNodeAccess {
        PipeAttributes getPipeAttributes();

        FaceState getFaceState(PipeDir dir);

        PortAttributes getPortAttributes(PipeDir dir);

        default boolean isPortActive(PipeDir dir) {
            return true;
        }

        default boolean acceptsItem(PipeDir dir, PipeItemStack stack) {
            return true;
        }
    }

    private final Level level;
    private final ChunkTicketPort chunkTickets;

    public Mc1211WorldPort(Level level) {
        this.level = level;
        this.chunkTickets = (level instanceof ServerLevel serverLevel)
                ? new VanillaChunkTicketAdapter(serverLevel)
                : NO_OP_TICKETS;
    }

    private static final ChunkTicketPort NO_OP_TICKETS = new ChunkTicketPort() {
        @Override
        public void acquire(int chunkX, int chunkZ) {
        }

        @Override
        public void release(int chunkX, int chunkZ) {
        }
    };

    @Override
    public long gameTime() {
        return level.getGameTime();
    }

    @Override
    public boolean isClientSide() {
        return level.isClientSide();
    }

    @Override
    public boolean isLoaded(PipePos pos) {
        return level.isLoaded(Mc1211Converters.toMcPos(pos));
    }

    @Override
    public boolean isPipe(PipePos pos) {
        BlockPos mcPos = Mc1211Converters.toMcPos(pos);
        if (!level.isLoaded(mcPos)) {
            return false;
        }
        return level.getBlockEntity(mcPos) instanceof PipeNodeAccess;
    }

    @Override
    public PipeAttributes getPipeAttributes(PipePos pos) {
        BlockEntity be = level.getBlockEntity(Mc1211Converters.toMcPos(pos));
        if (be instanceof PipeNodeAccess access) {
            return access.getPipeAttributes();
        }
        return null;
    }

    @Override
    public FaceState getFaceState(PipePos pos, PipeDir dir) {
        BlockEntity be = level.getBlockEntity(Mc1211Converters.toMcPos(pos));
        if (be instanceof PipeNodeAccess access) {
            return access.getFaceState(dir);
        }
        return FaceState.NONE;
    }

    @Override
    public PortAttributes getPortAttributes(PipePos pos, PipeDir dir) {
        BlockEntity be = level.getBlockEntity(Mc1211Converters.toMcPos(pos));
        if (be instanceof PipeNodeAccess access) {
            return access.getPortAttributes(dir);
        }
        return PortAttributes.DEFAULT_BUS;
    }

    @Override
    public boolean isPortActive(PipePos pos, PipeDir dir) {
        BlockEntity be = level.getBlockEntity(Mc1211Converters.toMcPos(pos));
        if (be instanceof PipeNodeAccess access) {
            return access.isPortActive(dir);
        }
        return true;
    }

    @Override
    public boolean acceptsItem(PipePos pos, PipeDir dir, PipeItemStack stack) {
        BlockEntity be = level.getBlockEntity(Mc1211Converters.toMcPos(pos));
        if (be instanceof PipeNodeAccess access) {
            return access.acceptsItem(dir, stack);
        }
        return true;
    }

    @Override
    public Optional<ItemContainerPort> resolveContainer(PipePos containerPos, PipeDir accessFace) {
        return ContainerPortResolver.resolve(level, containerPos, accessFace);
    }

    @Override
    public void dropItem(PipePos pos, PipeItemStack stack) {
        if (level.isClientSide() || stack.isEmpty()) {
            return;
        }
        ItemStack mcStack = Mc1211Converters.toMcStack(stack);
        if (!mcStack.isEmpty()) {
            ItemEntity entity = new ItemEntity(level, pos.x() + 0.5, pos.y() + 0.5, pos.z() + 0.5, mcStack);
            level.addFreshEntity(entity);
        }
    }

    @Override
    public ChunkTicketPort chunkTickets() {
        return chunkTickets;
    }
}
