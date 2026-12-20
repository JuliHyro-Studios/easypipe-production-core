package org.julihyrostudio.easypipe.production.neoforge.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.julihyrostudio.easypipe.production.api.filter.FilterCardData;
import org.julihyrostudio.easypipe.production.api.filter.FilterMode;
import org.julihyrostudio.easypipe.production.neoforge.network.ModNetwork;

import java.util.ArrayList;
import java.util.List;

/**
 * Zero-PNG, Zero-Blur handheld GUI for turning an Empty Filter into a named Filter Card.
 * Click items in your inventory below to add ghost items; click a ghost slot to remove it.
 */
public final class FilterConfigScreen extends Screen {
    private static final int MAX_GHOST_SLOTS = 9;
    private static final int SLOT_SIZE = 18;

    private record ClickBtn(int x, int y, int w, int h, Runnable action) {
    }

    private final InteractionHand hand;
    private final List<String> itemIds = new ArrayList<>();
    private final List<ClickBtn> buttons = new ArrayList<>();

    private FilterMode mode;
    private boolean matchTags;
    private String initialName;
    private EditBox nameBox;

    private int panelX, panelY, panelW, panelH;
    private int invX, invY;

    public FilterConfigScreen(InteractionHand hand, FilterCardData existing) {
        super(Component.literal("Filter Configuration"));
        this.hand = hand;
        if (existing != null) {
            this.initialName = existing.name();
            this.mode = existing.mode();
            this.matchTags = existing.matchTags();
            this.itemIds.addAll(existing.itemIds());
        } else {
            this.initialName = "My Filter";
            this.mode = FilterMode.WHITELIST;
            this.matchTags = false;
        }
    }

    @Override
    protected void init() {
        super.init();
        panelW = Math.min(width - 24, 340);
        panelH = Math.min(height - 24, 240);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        nameBox = new EditBox(font, panelX + 12, panelY + 34, panelW - 24, 18, Component.literal("Filter Name"));
        nameBox.setMaxLength(32);
        nameBox.setValue(initialName);
        addRenderableWidget(nameBox);

        invX = panelX + (panelW - SLOT_SIZE * 9) / 2;
        invY = panelY + panelH - SLOT_SIZE * 4 - 12;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        gg.fill(0, 0, width, height, 0xA8050A12);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        buttons.clear();
        renderBackground(gg, mouseX, mouseY, partialTick);

        gg.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xF5101827);
        gg.renderOutline(panelX, panelY, panelW, panelH, 0xFF334155);
        gg.fill(panelX, panelY, panelX + panelW, panelY + 24, 0xFF0F2942);
        gg.fill(panelX, panelY + 23, panelX + panelW, panelY + 24, 0xFF38BDF8);
        gg.drawString(font, "Filter Configuration", panelX + 10, panelY + 8, 0xFFF8FAFC, false);

        nameBox.render(gg, mouseX, mouseY, partialTick);

        // Mode & Match Tags row
        int rowY = panelY + 58;
        String modeLabel = mode == FilterMode.WHITELIST ? "WHITELIST" : "BLACKLIST";
        int modeCol = mode == FilterMode.WHITELIST ? 0xFF10B981 : 0xFFEF4444;
        drawBtn(gg, panelX + 12, rowY, 92, 18, modeLabel, true, modeCol, mouseX, mouseY, () -> mode = mode.toggle());
        drawBtn(gg, panelX + 110, rowY, 84, 18, matchTags ? "TAGS: ON" : "TAGS: OFF", matchTags, 0xFF38BDF8, mouseX, mouseY, () -> matchTags = !matchTags);
        drawBtn(gg, panelX + panelW - 114, rowY, 44, 18, "CLEAR", false, 0xFFF59E0B, mouseX, mouseY, itemIds::clear);
        drawBtn(gg, panelX + panelW - 66, rowY, 54, 18, "CONFIRM", true, 0xFF22C55E, mouseX, mouseY, this::commit);

        // 9 Ghost Filter Slots
        int gx = panelX + (panelW - MAX_GHOST_SLOTS * 22) / 2;
        int gy = panelY + 84;
        gg.drawString(font, "Ghost Items (click slot to remove):", gx, gy - 10, 0xFF94A3B8, false);
        for (int i = 0; i < MAX_GHOST_SLOTS; i++) {
            int sx = gx + i * 22;
            boolean has = i < itemIds.size();
            boolean hover = inRect(mouseX, mouseY, sx, gy, 20, 20);
            gg.fill(sx, gy, sx + 20, gy + 20, hover ? 0xFF1E3A5F : 0xFF0B1120);
            gg.renderOutline(sx, gy, 20, 20, has ? modeCol : 0xFF475569);
            if (has) {
                ResourceLocation rl = ResourceLocation.tryParse(itemIds.get(i));
                if (rl != null) {
                    Item item = BuiltInRegistries.ITEM.get(rl);
                    gg.renderItem(new ItemStack(item), sx + 2, gy + 2);
                }
                final int idx = i;
                buttons.add(new ClickBtn(sx, gy, 20, 20, () -> itemIds.remove(idx)));
            }
        }

        // Player Inventory (click any item to add as ghost sample)
        renderInventory(gg, mouseX, mouseY);
    }

    private void renderInventory(GuiGraphics gg, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        Inventory inv = mc.player.getInventory();
        gg.drawString(font, "Click item below to add ghost sample:", invX, invY - 10, 0xFF94A3B8, false);
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                drawInvSlot(gg, inv.getItem(9 + r * 9 + c), invX + c * SLOT_SIZE, invY + r * SLOT_SIZE, mx, my);
            }
        }
        int hotY = invY + 3 * SLOT_SIZE + 4;
        for (int c = 0; c < 9; c++) {
            drawInvSlot(gg, inv.getItem(c), invX + c * SLOT_SIZE, hotY, mx, my);
        }
    }

    private void drawInvSlot(GuiGraphics gg, ItemStack stack, int x, int y, int mx, int my) {
        boolean hover = inRect(mx, my, x, y, SLOT_SIZE - 1, SLOT_SIZE - 1);
        gg.fill(x, y, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, hover ? 0xFF1E3A5F : 0xFF111827);
        gg.renderOutline(x, y, SLOT_SIZE - 1, SLOT_SIZE - 1, 0xFF334155);
        if (!stack.isEmpty()) {
            gg.renderItem(stack, x + 1, y + 1);
            gg.renderItemDecorations(font, stack, x + 1, y + 1);
            buttons.add(new ClickBtn(x, y, SLOT_SIZE - 1, SLOT_SIZE - 1, () -> {
                String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                if (!itemIds.contains(id) && itemIds.size() < MAX_GHOST_SLOTS) {
                    itemIds.add(id);
                }
            }));
        }
    }

    private void commit() {
        String name = nameBox != null ? nameBox.getValue().trim() : initialName;
        if (name.isEmpty()) {
            name = "My Filter";
        }
        ModNetwork.sendCommitFilterCard(hand, new FilterCardData(name, mode, matchTags, itemIds));
        onClose();
    }

    private void drawBtn(GuiGraphics gg, int x, int y, int w, int h, String text, boolean active, int accent, int mx, int my, Runnable action) {
        boolean hover = inRect(mx, my, x, y, w, h);
        gg.fill(x, y, x + w, y + h, active ? 0xFF1E3A5F : (hover ? 0xFF334155 : 0xFF1E293B));
        gg.renderOutline(x, y, w, h, active ? accent : 0xFF475569);
        int tx = x + (w - font.width(text)) / 2;
        gg.drawString(font, text, tx, y + (h - 8) / 2, active ? accent : 0xFFE2E8F0, false);
        buttons.add(new ClickBtn(x, y, w, h, action));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = buttons.size() - 1; i >= 0; i--) {
                ClickBtn b = buttons.get(i);
                if (inRect(mouseX, mouseY, b.x(), b.y(), b.w(), b.h())) {
                    b.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
