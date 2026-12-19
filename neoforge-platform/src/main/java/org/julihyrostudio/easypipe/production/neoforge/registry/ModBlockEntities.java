package org.julihyrostudio.easypipe.production.neoforge.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.julihyrostudio.easypipe.production.api.ModInfo;
import org.julihyrostudio.easypipe.production.neoforge.block.PipeBlockEntity;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ModInfo.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PipeBlockEntity>> PIPE =
            BLOCK_ENTITIES.register("pipe", () -> BlockEntityType.Builder.of(
                    PipeBlockEntity::new,
                    ModBlocks.COPPER_PIPE.get(),
                    ModBlocks.IRON_PIPE.get(),
                    ModBlocks.GOLD_PIPE.get(),
                    ModBlocks.DIAMOND_PIPE.get()
            ).build(null));

    private ModBlockEntities() {
    }
}
