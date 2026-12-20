package org.julihyrostudio.easypipe.production.neoforge.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.julihyrostudio.easypipe.production.api.filter.FilterCardData;
import org.julihyrostudio.easypipe.production.neoforge.client.CardScreenOpener;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModDataComponents;

import java.util.List;

/**
 * Shared item class for Empty Filter (stackable blank) and Filter Card (configured via Data Components).
 * Hold in hand and Shift + Right-Click in air to open the handheld Filter Configuration GUI.
 */
public final class FilterCardItem extends Item {
    private final boolean empty;

    public FilterCardItem(Properties properties, boolean empty) {
        super(properties);
        this.empty = empty;
    }

    public boolean isEmptyTemplate() {
        return empty;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (level.isClientSide && FMLEnvironment.dist == Dist.CLIENT) {
                CardScreenOpener.openFilterConfig(hand, stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        if (!empty) {
            FilterCardData data = stack.get(ModDataComponents.FILTER_DATA.get());
            if (data != null && !data.name().isEmpty()) {
                return Component.literal(data.name());
            }
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (empty) {
            tooltip.add(Component.literal("§7Shift + Right-Click in air to configure"));
            return;
        }
        FilterCardData data = stack.get(ModDataComponents.FILTER_DATA.get());
        if (data == null) {
            tooltip.add(Component.literal("§8Unconfigured Filter Card"));
            return;
        }
        String modeCol = data.isEmptyWhitelist() ? "§c" : "§b";
        tooltip.add(Component.literal(modeCol + data.mode().name() + (data.matchTags() ? " §7(Match Tags)" : "")));
        if (data.itemIds().isEmpty()) {
            tooltip.add(Component.literal("§8No items listed"));
        } else {
            int show = Math.min(5, data.itemIds().size());
            for (int i = 0; i < show; i++) {
                tooltip.add(Component.literal("§7- §f" + data.itemIds().get(i)));
            }
            if (data.itemIds().size() > show) {
                tooltip.add(Component.literal("§8... +" + (data.itemIds().size() - show) + " more"));
            }
        }
        tooltip.add(Component.literal("§8Shift + Right-Click to edit"));
    }
}
