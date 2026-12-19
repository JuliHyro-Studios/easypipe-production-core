package org.julihyrostudio.easypipe.production.mc1211;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;

import java.util.Objects;

public final class Mc1211Converters {
    private Mc1211Converters() {
    }

    public static BlockPos toMcPos(PipePos pos) {
        return new BlockPos(pos.x(), pos.y(), pos.z());
    }

    public static PipePos toPipePos(BlockPos pos) {
        return new PipePos(pos.getX(), pos.getY(), pos.getZ());
    }

    public static Direction toMcDir(PipeDir dir) {
        return switch (dir) {
            case DOWN -> Direction.DOWN;
            case UP -> Direction.UP;
            case NORTH -> Direction.NORTH;
            case SOUTH -> Direction.SOUTH;
            case WEST -> Direction.WEST;
            case EAST -> Direction.EAST;
        };
    }

    public static PipeDir toPipeDir(Direction dir) {
        return switch (dir) {
            case DOWN -> PipeDir.DOWN;
            case UP -> PipeDir.UP;
            case NORTH -> PipeDir.NORTH;
            case SOUTH -> PipeDir.SOUTH;
            case WEST -> PipeDir.WEST;
            case EAST -> PipeDir.EAST;
        };
    }

    public static PipeItemStack toPipeStack(ItemStack stack) {
        if (stack.isEmpty()) {
            return PipeItemStack.EMPTY;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        int hash = Objects.hashCode(stack.getComponents());
        return new PipeItemStack(id.toString(), stack.getCount(), stack.getMaxStackSize(), hash);
    }

    public static ItemStack toMcStack(PipeItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ResourceLocation id = ResourceLocation.tryParse(stack.itemId());
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        return new ItemStack(item, Math.min(stack.count(), item.getDefaultMaxStackSize()));
    }
}
