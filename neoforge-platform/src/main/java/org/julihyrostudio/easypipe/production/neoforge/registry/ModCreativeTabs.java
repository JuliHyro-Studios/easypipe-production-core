package org.julihyrostudio.easypipe.production.neoforge.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.julihyrostudio.easypipe.production.api.ModInfo;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ModInfo.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB = TABS.register(
            "main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + ModInfo.MOD_ID))
                    .icon(() -> ModItems.IRON_PIPE.get().getDefaultInstance())
                    .displayItems((params, output) -> {
                        output.accept(ModItems.COPPER_PIPE.get());
                        output.accept(ModItems.IRON_PIPE.get());
                        output.accept(ModItems.GOLD_PIPE.get());
                        output.accept(ModItems.DIAMOND_PIPE.get());
                        output.accept(ModItems.STORAGE_BUS.get());
                        output.accept(ModItems.STORAGE_BUS_UPGRADE.get());
                        output.accept(ModItems.EMPTY_FILTER.get());
                        output.accept(ModItems.FILTER_CARD.get());
                    })
                    .build()
    );

    private ModCreativeTabs() {
    }
}
