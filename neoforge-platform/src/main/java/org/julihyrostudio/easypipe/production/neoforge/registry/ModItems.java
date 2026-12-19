package org.julihyrostudio.easypipe.production.neoforge.registry;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.julihyrostudio.easypipe.production.api.ModInfo;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ModInfo.MOD_ID);

    public static final DeferredItem<BlockItem> COPPER_PIPE = ITEMS.registerSimpleBlockItem(ModBlocks.COPPER_PIPE);
    public static final DeferredItem<BlockItem> IRON_PIPE = ITEMS.registerSimpleBlockItem(ModBlocks.IRON_PIPE);
    public static final DeferredItem<BlockItem> GOLD_PIPE = ITEMS.registerSimpleBlockItem(ModBlocks.GOLD_PIPE);
    public static final DeferredItem<BlockItem> DIAMOND_PIPE = ITEMS.registerSimpleBlockItem(ModBlocks.DIAMOND_PIPE);

    public static final DeferredItem<Item> STORAGE_BUS_UPGRADE = ITEMS.register(
            "storage_bus_upgrade",
            () -> new Item(new Item.Properties().stacksTo(16))
    );

    private ModItems() {
    }
}
