package org.julihyrostudio.easypipe.production.neoforge.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.julihyrostudio.easypipe.production.api.filter.FilterCardData;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModDataComponents;

/**
 * Client-only screen opener so Item classes never reference client Screen classes on dedicated servers.
 */
public final class CardScreenOpener {
    private CardScreenOpener() {
    }

    public static void openFilterConfig(InteractionHand hand, ItemStack stack) {
        FilterCardData existing = stack.get(ModDataComponents.FILTER_DATA.get());
        Minecraft.getInstance().setScreen(new FilterConfigScreen(hand, existing));
    }
}
