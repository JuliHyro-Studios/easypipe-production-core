package org.julihyrostudio.easypipe.production.neoforge.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.julihyrostudio.easypipe.production.api.ModInfo;
import org.julihyrostudio.easypipe.production.api.model.PipeTier;
import org.julihyrostudio.easypipe.production.neoforge.block.EasyPipeBlock;
import org.julihyrostudio.easypipe.production.neoforge.block.StorageBusBlock;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ModInfo.MOD_ID);

    public static final DeferredBlock<Block> COPPER_PIPE = registerPipe(PipeTier.COPPER, MapColor.COLOR_ORANGE);
    public static final DeferredBlock<Block> IRON_PIPE = registerPipe(PipeTier.IRON, MapColor.METAL);
    public static final DeferredBlock<Block> GOLD_PIPE = registerPipe(PipeTier.GOLD, MapColor.GOLD);
    public static final DeferredBlock<Block> DIAMOND_PIPE = registerPipe(PipeTier.DIAMOND, MapColor.DIAMOND);

    public static final DeferredBlock<Block> STORAGE_BUS = BLOCKS.register("storage_bus", () -> new StorageBusBlock(
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5F, 3.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
    ));

    private static DeferredBlock<Block> registerPipe(PipeTier tier, MapColor color) {
        return BLOCKS.register(tier.blockName(), () -> new EasyPipeBlock(
                tier,
                BlockBehaviour.Properties.of()
                        .mapColor(color)
                        .strength(1.5F, 3.0F)
                        .sound(SoundType.COPPER)
                        .noOcclusion()
        ));
    }

    private ModBlocks() {
    }
}
