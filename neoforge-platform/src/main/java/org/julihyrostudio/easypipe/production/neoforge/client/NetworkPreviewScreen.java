package org.julihyrostudio.easypipe.production.neoforge.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;
import org.julihyrostudio.easypipe.production.api.math.Box3D;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.preview.DeadlockIssue;
import org.julihyrostudio.easypipe.production.api.preview.NetworkLogEntry;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.BusPreview;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.ContainerPart;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.ContainerPreview;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NetworkPreviewSnapshot;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NodePreview;
import org.julihyrostudio.easypipe.production.api.preview.PreviewAction;
import org.julihyrostudio.easypipe.production.api.preview.PreviewActionHandler;
import org.julihyrostudio.easypipe.production.neoforge.block.EasyPipeBlock;
import org.julihyrostudio.easypipe.production.neoforge.block.FaceStateProperty;
import org.julihyrostudio.easypipe.production.neoforge.block.StorageBusBlock;
import org.julihyrostudio.easypipe.production.neoforge.network.ModNetwork;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModItems;
import org.julihyrostudio.easypipe.production.shared.hitbox.PipeHitboxResolver;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 3-Tab Procedural Zero-PNG Network Control Center (Overlap-proof & Auto-wrapping):
 *  - PREVIEW: Full 3D viewport, Double Chest/multiblock rendering, JEI-style hover tooltips, red deadlock highlights.
 *  - CONFIGURATION: Node/Bus selector, mode/priority controls, server-verified upgrade slots & live player inventory sync.
 *  - DIAGNOSTICS: Wrapped deadlock list with VIEW jump-to-3D + wrapped, scrollable per-network ring-buffer log viewer.
 */
public final class NetworkPreviewScreen extends Screen {
    private static final int MAX_VISIBLE_ACTIONS = 3;
    private static final int ROW_H = 26;
    private static final int LINE_H = 10;
    private static final int SCROLL_STEP = 20;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    public enum Tab {
        PREVIEW,
        CONFIGURATION,
        DIAGNOSTICS
    }

    private enum LogFilter {
        ALL,
        INFO,
        WARNING,
        DEADLOCK
    }

    private record RowEntry(
            PipePos pipePos,
            PipeDir busDir,
            String label,
            String detail,
            int accentColor,
            FaceState busState,
            int level,
            int maxLevel,
            int upgrades,
            int priority,
            List<PreviewAction> actions,
            boolean storageBus
    ) {
        boolean isBus() {
            return busDir != null;
        }
    }

    private record ClickButton(int x, int y, int w, int h, Runnable action) {
    }

    private record HoverTarget(List<Component> lines, double screenDistSq) {
    }

    private NetworkPreviewSnapshot snapshot;
    private PreviewActionHandler actionHandler;
    private final Set<PipePos> memberPositions = new HashSet<>();
    private final Set<PipePos> highlightedDeadlockPositions = new HashSet<>();
    private final List<RowEntry> rows = new ArrayList<>();
    private final List<ClickButton> clickButtons = new ArrayList<>();

    private Tab activeTab = Tab.PREVIEW;
    private LogFilter logFilter = LogFilter.ALL;

    private double centerX, centerY, centerZ;
    private float yaw = -38.0F;
    private float pitch = 28.0F;
    private float zoom = 28.0F;
    private boolean dragging = false;

    private int scrollOffset = 0;
    private int issueScroll = 0;
    private int logScroll = 0;
    private int lastIssueMaxScroll = 0;
    private int lastLogMaxScroll = 0;
    private int lastCfgMaxScroll = 0;
    private int selectedRow = 0;
    private int selectedIssue = -1;

    private int panelX, panelY, panelW, panelH;
    private int tabBarY, tabBarH;
    private int bodyX, bodyY, bodyW, bodyH;

    // Preview tab layout
    private int viewX, viewY, viewW, viewH;

    // Configuration tab layout
    private int cfgListX, cfgListY, cfgListW, cfgListH;
    private int cfgDetailX, cfgDetailY, cfgDetailW, cfgDetailH;
    private int invBoxX, invBoxY, invBoxW, invBoxH;
    private int invX, invY;
    private final int invSlotSize = 18;

    // Diagnostics tab layout
    private int issueListX, issueListY, issueListW, issueListH;
    private int logListX, logListY, logListW, logListH;

    public NetworkPreviewScreen(NetworkPreviewSnapshot snapshot) {
        this(snapshot, null);
    }

    public NetworkPreviewScreen(NetworkPreviewSnapshot snapshot, PreviewActionHandler actionHandler) {
        super(Component.literal(snapshot.title()));
        this.actionHandler = actionHandler;
        applySnapshot(snapshot);
    }

    public static void openOrRefresh(NetworkPreviewSnapshot snapshot) {
        openOrRefresh(snapshot, null);
    }

    public static void openOrRefresh(NetworkPreviewSnapshot snapshot, PreviewActionHandler actionHandler) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof NetworkPreviewScreen existing) {
            if (actionHandler != null || !existing.snapshot.providerId().equals(snapshot.providerId())) {
                existing.actionHandler = actionHandler;
            }
            existing.applySnapshot(snapshot);
        } else {
            mc.setScreen(new NetworkPreviewScreen(snapshot, actionHandler));
        }
    }

    public void applySnapshot(NetworkPreviewSnapshot snapshot) {
        this.snapshot = snapshot;
        this.memberPositions.clear();
        this.rows.clear();

        if (snapshot.nodes().isEmpty() && snapshot.containers().isEmpty()) {
            this.centerX = this.centerY = this.centerZ = 0.0;
            this.selectedRow = 0;
            return;
        }

        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;

        for (NodePreview n : snapshot.nodes()) {
            PipePos p = n.pos();
            memberPositions.add(p);
            minX = Math.min(minX, p.x()); maxX = Math.max(maxX, p.x() + 1);
            minY = Math.min(minY, p.y()); maxY = Math.max(maxY, p.y() + 1);
            minZ = Math.min(minZ, p.z()); maxZ = Math.max(maxZ, p.z() + 1);

            String shortName = (n.label() != null && !n.label().isEmpty())
                    ? n.label()
                    : (n.blockId().contains(":") ? n.blockId().substring(n.blockId().indexOf(':') + 1) : n.blockId());
            int nodeAccent = n.accentColor() != 0 ? n.accentColor() : 0xFF60A5FA;

            rows.add(new RowEntry(
                    p, null,
                    String.format(Locale.ROOT, "%s [Lv.%d/%d]", shortName, n.pipeLevel(), PipeAttributes.MAX_LEVEL),
                    String.format(Locale.ROOT, "(%d,%d,%d) %.2f b/t · B%d · U+%d", p.x(), p.y(), p.z(), n.speed(), n.maxBundle(), n.pipeUpgrades()),
                    nodeAccent,
                    null,
                    n.pipeLevel(),
                    PipeAttributes.MAX_LEVEL,
                    n.pipeUpgrades(),
                    0,
                    n.actions(),
                    n.blockId().endsWith(":storage_bus")
            ));

            for (PipeDir dir : PipeDir.values()) {
                BusPreview b = n.faces().get(dir);
                if (b == null || !b.state().isContainerBus()) {
                    continue;
                }
                int col = b.accentColor() != 0 ? b.accentColor() : switch (b.state()) {
                    case EXPORT -> 0xFF34D399;
                    case IMPORT -> 0xFF38BDF8;
                    default -> 0xFFF87171;
                };
                String sym = switch (b.state()) {
                    case EXPORT -> ">";
                    case IMPORT -> "<";
                    default -> "X";
                };
                List<PreviewAction> actions = b.actions();
                if (actions.isEmpty() && "easypipeproductcore".equals(snapshot.providerId())) {
                    actions = List.of(
                            new PreviewAction("bus_export", "EXP >", 0xFF10B981, b.state() == FaceState.EXPORT),
                            new PreviewAction("bus_import", "IMP <", 0xFF38BDF8, b.state() == FaceState.IMPORT),
                            new PreviewAction("bus_disabled", "OFF X", 0xFFF87171, b.state() == FaceState.DISABLED)
                    );
                }
                rows.add(new RowEntry(
                        p, dir,
                        String.format(Locale.ROOT, "Bus %s [%s] Lv.%d/%d", sym, dir.name(), b.level(), PortAttributes.MAX_LEVEL),
                        String.format(Locale.ROOT, "%s · %dt · x%d · P%d · U+%d", b.state().name(), b.intervalTicks(), b.batchCount(), b.priority(), b.upgrades()),
                        col,
                        b.state(),
                        b.level(),
                        PortAttributes.MAX_LEVEL,
                        b.upgrades(),
                        b.priority(),
                        actions,
                        n.blockId().endsWith(":storage_bus")
                ));
            }
        }

        for (ContainerPreview c : snapshot.containers()) {
            if (c.structureId() != null && c.structureId().startsWith("sb:")) {
                continue;
            }
            for (ContainerPart part : c.parts()) {
                PipePos p = part.pos();
                minX = Math.min(minX, p.x()); maxX = Math.max(maxX, p.x() + 1);
                minY = Math.min(minY, p.y()); maxY = Math.max(maxY, p.y() + 1);
                minZ = Math.min(minZ, p.z()); maxZ = Math.max(maxZ, p.z() + 1);
            }
        }

        if (Double.isFinite(minX)) {
            this.centerX = (minX + maxX) * 0.5;
            this.centerY = (minY + maxY) * 0.5;
            this.centerZ = (minZ + maxZ) * 0.5;
            double span = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
            if (zoom < 1.0F || (selectedRow == 0 && scrollOffset == 0)) {
                this.zoom = (float) Math.max(8.0, Math.min(48.0, 210.0 / Math.max(2.0, span)));
            }
        }

        if (selectedRow >= rows.size()) {
            selectedRow = Math.max(0, rows.size() - 1);
        }

        if (selectedIssue < 0) {
            highlightedDeadlockPositions.clear();
            for (DeadlockIssue issue : snapshot.issues()) {
                if (issue.severity() == DeadlockIssue.Severity.DEADLOCK) {
                    highlightedDeadlockPositions.addAll(issue.affectedPositions());
                }
            }
        }
    }

    @Override
    protected void init() {
        super.init();
        panelW = Math.min(width - 20, 780);
        panelH = Math.min(height - 20, 430);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        tabBarY = panelY + 26;
        tabBarH = 22;

        int pad = 8;
        bodyX = panelX + pad;
        bodyY = tabBarY + tabBarH + pad;
        bodyW = panelW - pad * 2;
        bodyH = panelH - (bodyY - panelY) - pad;

        // PREVIEW tab layout (2 lines reserved below viewport for wrapped status strip)
        viewX = bodyX;
        viewY = bodyY;
        viewW = bodyW;
        viewH = Math.max(80, bodyH - 26);

        // CONFIGURATION tab layout — strict non-overlapping boxes computed from invBoxH
        invBoxW = Math.min(bodyW, invSlotSize * 9 + 16);
        invBoxH = invSlotSize * 4 + 22; // header (12) + 3 rows (54) + gap (4) + hotbar (18) + bottom pad (6) = 94
        invBoxX = bodyX + (bodyW - invBoxW) / 2;
        invBoxY = bodyY + bodyH - invBoxH;
        invX = invBoxX + (invBoxW - invSlotSize * 9) / 2;
        invY = invBoxY + 14;

        int topCfgH = Math.max(90, invBoxY - bodyY - 8);
        cfgListX = bodyX;
        cfgListY = bodyY;
        cfgListW = Math.max(120, (int) (bodyW * 0.42));
        cfgListH = topCfgH;

        cfgDetailX = cfgListX + cfgListW + 8;
        cfgDetailY = bodyY;
        cfgDetailW = Math.max(140, bodyW - cfgListW - 8);
        cfgDetailH = topCfgH;

        // DIAGNOSTICS tab layout — clean gap between issues section and log header
        int issueHeaderH = 14;
        int logHeaderH = 20;
        int sectionGap = 8;
        int remaining = Math.max(80, bodyH - issueHeaderH - logHeaderH - sectionGap);
        issueListX = bodyX;
        issueListY = bodyY + issueHeaderH;
        issueListW = bodyW;
        issueListH = Math.max(44, (int) (remaining * 0.40));

        logListX = bodyX;
        logListY = issueListY + issueListH + sectionGap + logHeaderH;
        logListW = bodyW;
        logListH = Math.max(44, bodyY + bodyH - logListY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // Disable Minecraft 1.21's automatic Gaussian blur shader so the 3D preview & text are razor-sharp.
    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        gg.fill(0, 0, width, height, 0xA8050A12);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        clickButtons.clear();
        this.renderBackground(gg, mouseX, mouseY, partialTick);

        // Main procedural frame (0 PNG!)
        gg.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xF5101827);
        gg.renderOutline(panelX, panelY, panelW, panelH, 0xFF334155);

        // Topbar
        gg.fill(panelX, panelY, panelX + panelW, panelY + 26, 0xFF0F2942);
        gg.fill(panelX, panelY + 25, panelX + panelW, panelY + 26, 0xFF1D4ED8);

        // Topbar status badge
        String badgeText = !snapshot.badgeText().isEmpty()
                ? snapshot.badgeText()
                : (snapshot.backpressured() ? "DEADLOCK" : "HEALTHY");
        int badgeBorder = snapshot.badgeColor() != 0
                ? snapshot.badgeColor()
                : (snapshot.backpressured() ? 0xFFEF4444 : 0xFF10B981);
        int badgeBg = ((badgeBorder & 0x00FFFFFF) >> 2) | 0xFF000000;
        int bw = font.width(badgeText) + 12;
        int bx = panelX + panelW - bw - 10;
        gg.fill(bx, panelY + 5, bx + bw, panelY + 21, badgeBg);
        gg.renderOutline(bx, panelY + 5, bw, 16, badgeBorder);
        gg.drawString(font, badgeText, bx + 6, panelY + 9, 0xFFFFFFFF, false);

        String title = fitText(snapshot.title(), Math.max(60, bx - (panelX + 18)));
        gg.drawString(font, title, panelX + 10, panelY + 9, 0xFFF8FAFC, false);

        renderTabBar(gg, mouseX, mouseY);

        switch (activeTab) {
            case PREVIEW -> renderPreviewTab(gg, mouseX, mouseY, partialTick);
            case CONFIGURATION -> renderConfigTab(gg, mouseX, mouseY);
            case DIAGNOSTICS -> renderDiagnosticsTab(gg, mouseX, mouseY);
        }
    }

    private void renderTabBar(GuiGraphics gg, int mouseX, int mouseY) {
        gg.fill(panelX + 1, tabBarY, panelX + panelW - 1, tabBarY + tabBarH, 0xFF0B1120);
        gg.fill(panelX + 1, tabBarY + tabBarH - 1, panelX + panelW - 1, tabBarY + tabBarH, 0xFF334155);

        int tx = panelX + 8;
        int issueCount = snapshot.issues().size();
        String diagLabel = issueCount > 0 ? "DIAGNOSTICS (" + issueCount + ")" : "DIAGNOSTICS";

        tx = drawTabButton(gg, tx, "PREVIEW", Tab.PREVIEW, 0xFF38BDF8, mouseX, mouseY);
        tx = drawTabButton(gg, tx, "CONFIGURATION", Tab.CONFIGURATION, 0xFF34D399, mouseX, mouseY);
        drawTabButton(gg, tx, diagLabel, Tab.DIAGNOSTICS, issueCount > 0 ? 0xFFEF4444 : 0xFFF59E0B, mouseX, mouseY);

        String refText = "↻ REFRESH";
        int rw = font.width(refText) + 12;
        int rx = panelX + panelW - rw - 8;
        drawActionBtn(gg, rx, tabBarY + 3, rw, 16, refText, false, 0xFF60A5FA, mouseX, mouseY, this::triggerRefresh);
    }

    private int drawTabButton(GuiGraphics gg, int x, String label, Tab tab, int accent, int mx, int my) {
        int w = font.width(label) + 16;
        boolean selected = activeTab == tab;
        boolean hover = inRect(mx, my, x, tabBarY + 2, w, tabBarH - 2);
        int bg = selected ? 0xFF1E293B : (hover ? 0xFF162033 : 0xFF0B1120);
        gg.fill(x, tabBarY + 2, x + w, tabBarY + tabBarH, bg);
        if (selected) {
            gg.fill(x, tabBarY + tabBarH - 2, x + w, tabBarY + tabBarH, accent);
        }
        gg.drawString(font, label, x + 8, tabBarY + 7, selected ? 0xFFFFFFFF : 0xFF94A3B8, false);
        clickButtons.add(new ClickButton(x, tabBarY + 2, w, tabBarH - 2, () -> activeTab = tab));
        return x + w + 4;
    }

    // =========================================================================
    // TAB 1: PREVIEW (3D Viewport + JEI Hover Tooltips + Red Deadlock Outline)
    // =========================================================================
    private void renderPreviewTab(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        gg.fill(viewX, viewY, viewX + viewW, viewY + viewH, 0xFF0B1120);
        gg.renderOutline(viewX, viewY, viewW, viewH, 0xFF334155);

        render3DPreview(gg, partialTick);

        // Wrapped compact status strip below 3D viewport (max 2 lines)
        String statsLine1 = String.format(Locale.ROOT,
                "Pipes: %d · Structures: %d · Bundles: %d · Bus E:%d I:%d X:%d",
                snapshot.totalPipes(), snapshot.containers().size(), snapshot.activeBundles(),
                snapshot.exportBuses(), snapshot.importBuses(), snapshot.disabledBuses());
        String statsLine2 = String.format(Locale.ROOT,
                "Speed: avg %.2f / max %.2f b/t · Upgrades: Pipe+%d Bus+%d",
                snapshot.avgSpeed(), snapshot.maxSpeed(),
                snapshot.totalPipeUpgrades(), snapshot.totalBusUpgrades());
        int sy = viewY + viewH + 4;
        gg.drawString(font, fitText(statsLine1, viewW - 4), viewX + 2, sy, 0xFFCBD5E1, false);
        gg.drawString(font, fitText(statsLine2, viewW - 4), viewX + 2, sy + 10, 0xFF94A3B8, false);

        String hint = "Drag: Rotate · Scroll: Zoom · Hover: Info";
        gg.drawString(font, fitText(hint, viewW - 16), viewX + viewW - Math.min(viewW - 16, font.width(hint)) - 8, viewY + 8, 0xFF64748B, false);

        if (inRect(mouseX, mouseY, viewX, viewY, viewW, viewH) && !dragging) {
            HoverTarget hovered = findHovered3DTarget(mouseX, mouseY);
            if (hovered != null) {
                gg.renderComponentTooltip(font, hovered.lines(), mouseX, mouseY);
            }
        }
    }

    private void render3DPreview(GuiGraphics gg, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        gg.enableScissor(viewX + 1, viewY + 1, viewX + viewW - 1, viewY + viewH - 1);

        PoseStack ps = gg.pose();
        ps.pushPose();
        ps.translate(viewX + viewW * 0.5F, viewY + viewH * 0.5F, 260.0F);
        ps.scale(zoom, -zoom, zoom);
        ps.mulPose(Axis.XP.rotationDegrees(pitch));
        ps.mulPose(Axis.YP.rotationDegrees(yaw));
        ps.translate(-centerX, -centerY, -centerZ);

        Lighting.setupForEntityInInventory();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        BlockRenderDispatcher brd = mc.getBlockRenderer();
        ItemRenderer itemRenderer = mc.getItemRenderer();

        for (NodePreview n : snapshot.nodes()) {
            ResourceLocation id = ResourceLocation.tryParse(n.blockId());
            if (id == null) {
                continue;
            }
            Block block = BuiltInRegistries.BLOCK.get(id);
            if (block == null) {
                continue;
            }
            BlockState bs = block.defaultBlockState();
            if (block instanceof EasyPipeBlock) {
                for (PipeDir d : PipeDir.values()) {
                    BusPreview b = n.faces().get(d);
                    if (b != null) {
                        bs = bs.setValue(EasyPipeBlock.propertyFor(d), FaceStateProperty.fromApi(b.state()));
                    }
                }
            } else if (block instanceof StorageBusBlock) {
                ContainerPreview sbEntry = findStorageBusPreview(n.pos());
                if (sbEntry != null && !sbEntry.parts().isEmpty()) {
                    bs = applyStateProperties(bs, sbEntry.parts().get(0).stateProperties());
                }
            }
            ps.pushPose();
            ps.translate(n.pos().x(), n.pos().y(), n.pos().z());
            brd.renderSingleBlock(bs, ps, buffers, 15728880, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }

        for (ContainerPreview c : snapshot.containers()) {
            if (c.structureId() != null && c.structureId().startsWith("sb:")) {
                continue;
            }
            for (ContainerPart part : c.parts()) {
                ResourceLocation id = ResourceLocation.tryParse(part.blockId());
                if (id == null) {
                    continue;
                }
                Block block = BuiltInRegistries.BLOCK.get(id);
                if (block == null) {
                    continue;
                }
                BlockState bs = applyStateProperties(block.defaultBlockState(), part.stateProperties());
                ps.pushPose();
                ps.translate(part.pos().x(), part.pos().y(), part.pos().z());
                brd.renderSingleBlock(bs, ps, buffers, 15728880, OverlayTexture.NO_OVERLAY);
                ps.popPose();
            }
        }

        long gameTime = mc.level.getGameTime();
        for (ClientBundleTracker.RenderBundle bundle : ClientBundleTracker.activeBundles()) {
            boolean belongs = false;
            for (PipePos rp : bundle.route()) {
                if (memberPositions.contains(rp)) {
                    belongs = true;
                    break;
                }
            }
            if (!belongs) {
                continue;
            }
            double[] pos = bundle.interpolate(gameTime, partialTick);
            ResourceLocation id = ResourceLocation.tryParse(bundle.itemId());
            if (id == null) {
                continue;
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            ps.pushPose();
            ps.translate(pos[0], pos[1], pos[2]);
            ps.scale(0.45F, 0.45F, 0.45F);
            itemRenderer.renderStatic(
                    new ItemStack(item, 1), ItemDisplayContext.FIXED, 15728880,
                    OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, 0
            );
            ps.popPose();
        }

        for (PreviewNodeRenderer hook : EasyPipeClientPreviewApi.nodeRenderers()) {
            hook.render(snapshot, ps, buffers, partialTick);
        }

        VertexConsumer lineBuf = buffers.getBuffer(RenderType.lines());

        if (selectedRow >= 0 && selectedRow < rows.size()) {
            RowEntry sel = rows.get(selectedRow);
            Box3D b = sel.isBus() ? PipeHitboxResolver.plateBox(sel.busDir()) : PipeHitboxResolver.CORE_BOX;
            AABB box = new AABB(
                    sel.pipePos().x() + b.minX() - 0.03,
                    sel.pipePos().y() + b.minY() - 0.03,
                    sel.pipePos().z() + b.minZ() - 0.03,
                    sel.pipePos().x() + b.maxX() + 0.03,
                    sel.pipePos().y() + b.maxY() + 0.03,
                    sel.pipePos().z() + b.maxZ() + 0.03
            );
            LevelRenderer.renderLineBox(ps, lineBuf, box, 1.0F, 0.85F, 0.20F, 1.0F);
        }

        for (PipePos dp : highlightedDeadlockPositions) {
            AABB box = new AABB(dp.x() - 0.04, dp.y() - 0.04, dp.z() - 0.04, dp.x() + 1.04, dp.y() + 1.04, dp.z() + 1.04);
            LevelRenderer.renderLineBox(ps, lineBuf, box, 1.0F, 0.20F, 0.20F, 0.95F);
        }

        for (ContainerPreview c : snapshot.containers()) {
            if (c.accentColor() == 0 || c.parts().size() <= 1) {
                continue;
            }
            double bMinX = Double.POSITIVE_INFINITY, bMinY = Double.POSITIVE_INFINITY, bMinZ = Double.POSITIVE_INFINITY;
            double bMaxX = Double.NEGATIVE_INFINITY, bMaxY = Double.NEGATIVE_INFINITY, bMaxZ = Double.NEGATIVE_INFINITY;
            for (ContainerPart part : c.parts()) {
                PipePos p = part.pos();
                bMinX = Math.min(bMinX, p.x()); bMaxX = Math.max(bMaxX, p.x() + 1);
                bMinY = Math.min(bMinY, p.y()); bMaxY = Math.max(bMaxY, p.y() + 1);
                bMinZ = Math.min(bMinZ, p.z()); bMaxZ = Math.max(bMaxZ, p.z() + 1);
            }
            float r = ((c.accentColor() >> 16) & 0xFF) / 255.0F;
            float g = ((c.accentColor() >> 8) & 0xFF) / 255.0F;
            float bl = (c.accentColor() & 0xFF) / 255.0F;
            LevelRenderer.renderLineBox(ps, lineBuf, new AABB(bMinX - 0.02, bMinY - 0.02, bMinZ - 0.02, bMaxX + 0.02, bMaxY + 0.02, bMaxZ + 0.02), r, g, bl, 0.85F);
        }

        buffers.endBatch();
        Lighting.setupFor3DItems();
        ps.popPose();
        gg.disableScissor();
    }

    private HoverTarget findHovered3DTarget(int mouseX, int mouseY) {
        double maxDistSq = (zoom * 0.65) * (zoom * 0.65);
        HoverTarget best = null;
        float cx = viewX + viewW * 0.5F;
        float cy = viewY + viewH * 0.5F;
        Quaternionf rot = new Quaternionf().rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw));

        for (NodePreview n : snapshot.nodes()) {
            double[] proj = projectPoint(n.pos().x() + 0.5, n.pos().y() + 0.5, n.pos().z() + 0.5, cx, cy, rot);
            double dx = mouseX - proj[0];
            double dy = mouseY - proj[1];
            double dSq = dx * dx + dy * dy;
            if (dSq <= maxDistSq && (best == null || dSq < best.screenDistSq())) {
                List<Component> lines = new ArrayList<>();
                lines.add(Component.literal("§b" + n.blockId() + " §7[Lv." + n.pipeLevel() + "/" + PipeAttributes.MAX_LEVEL + "]"));
                lines.add(Component.literal(String.format(Locale.ROOT, "§7Pos: §f%d, %d, %d", n.pos().x(), n.pos().y(), n.pos().z())));
                lines.add(Component.literal(String.format(Locale.ROOT, "§7Speed: §f%.2f b/t §7· Bundle: §f%d §7· Upgrades: §a+%d", n.speed(), n.maxBundle(), n.pipeUpgrades())));
                for (PipeDir d : PipeDir.values()) {
                    BusPreview b = n.faces().get(d);
                    if (b != null && b.state().isContainerBus()) {
                        lines.add(Component.literal(String.format(Locale.ROOT, "§e%s Bus: §f%s Lv.%d (%dt, x%d, P%d)", d.name(), b.state().name(), b.level(), b.intervalTicks(), b.batchCount(), b.priority())));
                    }
                }
                if (highlightedDeadlockPositions.contains(n.pos())) {
                    lines.add(Component.literal("§c⚠ Affected by DEADLOCK/ISSUE"));
                }
                best = new HoverTarget(lines, dSq);
            }
        }

        for (ContainerPreview c : snapshot.containers()) {
            if (c.structureId() != null && c.structureId().startsWith("sb:")) {
                continue;
            }
            for (ContainerPart part : c.parts()) {
                double[] proj = projectPoint(part.pos().x() + 0.5, part.pos().y() + 0.5, part.pos().z() + 0.5, cx, cy, rot);
                double dx = mouseX - proj[0];
                double dy = mouseY - proj[1];
                double dSq = dx * dx + dy * dy;
                if (dSq <= maxDistSq && (best == null || dSq < best.screenDistSq())) {
                    List<Component> lines = new ArrayList<>();
                    String title = !c.displayName().isEmpty() ? c.displayName() : part.blockId();
                    lines.add(Component.literal("§6" + title));
                    lines.add(Component.literal(String.format(Locale.ROOT, "§7Pos: §f%d, %d, %d", part.pos().x(), part.pos().y(), part.pos().z())));
                    if (c.parts().size() > 1) {
                        lines.add(Component.literal("§eMultiblock: §f" + c.parts().size() + " blocks"));
                    }
                    best = new HoverTarget(lines, dSq);
                }
            }
        }
        return best;
    }

    private double[] projectPoint(double wx, double wy, double wz, float cx, float cy, Quaternionf rot) {
        Vector3f v = new Vector3f((float) (wx - centerX), (float) (wy - centerY), (float) (wz - centerZ));
        rot.transform(v);
        return new double[]{cx + v.x * zoom, cy - v.y * zoom};
    }

    // =========================================================================
    // TAB 2: CONFIGURATION (Strict non-overlapping layout + wrapped text)
    // =========================================================================
    private void renderConfigTab(GuiGraphics gg, int mouseX, int mouseY) {
        // Left scrollable node/bus list
        gg.fill(cfgListX, cfgListY, cfgListX + cfgListW, cfgListY + cfgListH, 0xFF0F172A);
        gg.renderOutline(cfgListX, cfgListY, cfgListW, cfgListH, 0xFF334155);

        int innerH = cfgListH - 4;
        lastCfgMaxScroll = Math.max(0, rows.size() * ROW_H - innerH);
        scrollOffset = Math.max(0, Math.min(scrollOffset, lastCfgMaxScroll));

        int listClipRight = cfgListX + cfgListW - (lastCfgMaxScroll > 0 ? 7 : 3);
        int textMaxW = Math.max(40, listClipRight - (cfgListX + 10));

        gg.enableScissor(cfgListX + 1, cfgListY + 1, listClipRight, cfgListY + cfgListH - 1);
        for (int i = 0; i < rows.size(); i++) {
            int ry = cfgListY + 2 + i * ROW_H - scrollOffset;
            if (ry + ROW_H < cfgListY + 1 || ry > cfgListY + cfgListH - 1) {
                continue;
            }
            RowEntry r = rows.get(i);
            boolean isSel = i == selectedRow;
            int visTop = Math.max(ry, cfgListY + 1);
            int visBot = Math.min(ry + ROW_H - 2, cfgListY + cfgListH - 1);
            boolean hovered = inRect(mouseX, mouseY, cfgListX + 2, visTop, listClipRight - (cfgListX + 2), Math.max(0, visBot - visTop));
            int bg = isSel ? 0xFF1E3A5F : (hovered ? 0xFF1E293B : 0xFF0B1120);
            gg.fill(cfgListX + 2, ry, listClipRight, ry + ROW_H - 2, bg);
            gg.fill(cfgListX + 2, ry, cfgListX + 5, ry + ROW_H - 2, r.accentColor());
            gg.drawString(font, fitText(r.label(), textMaxW), cfgListX + 8, ry + 3, 0xFFF1F5F9, false);
            gg.drawString(font, fitText(r.detail(), textMaxW), cfgListX + 8, ry + 13, 0xFF94A3B8, false);
            if (visBot > visTop) {
                final int idx = i;
                clickButtons.add(new ClickButton(cfgListX + 2, visTop, listClipRight - (cfgListX + 2), visBot - visTop, () -> selectedRow = idx));
            }
        }
        gg.disableScissor();
        drawScrollbar(gg, cfgListX + cfgListW - 5, cfgListY + 2, 3, innerH, scrollOffset, lastCfgMaxScroll, rows.size() * ROW_H);

        // Right configuration panel (scissor-clipped so nothing can ever escape)
        gg.fill(cfgDetailX, cfgDetailY, cfgDetailX + cfgDetailW, cfgDetailY + cfgDetailH, 0xFF0F172A);
        gg.renderOutline(cfgDetailX, cfgDetailY, cfgDetailW, cfgDetailH, 0xFF334155);

        gg.enableScissor(cfgDetailX + 1, cfgDetailY + 1, cfgDetailX + cfgDetailW - 1, cfgDetailY + cfgDetailH - 1);
        if (selectedRow >= 0 && selectedRow < rows.size()) {
            RowEntry sel = rows.get(selectedRow);
            int dx = cfgDetailX + 8;
            int dy = cfgDetailY + 8;
            int innerW = cfgDetailW - 16;
            BlockPos bp = new BlockPos(sel.pipePos().x(), sel.pipePos().y(), sel.pipePos().z());

            gg.drawString(font, fitText(sel.label(), innerW), dx, dy, 0xFFF8FAFC, false);
            gg.drawString(font, fitText(sel.detail(), innerW), dx, dy + 11, 0xFF94A3B8, false);

            int curY = dy + 25;
            if (!sel.actions().isEmpty()) {
                int count = Math.min(MAX_VISIBLE_ACTIONS, sel.actions().size());
                int gap = 4;
                int bw = Math.max(36, (innerW - gap * (count - 1)) / count);
                for (int i = 0; i < count; i++) {
                    PreviewAction a = sel.actions().get(i);
                    int bx = dx + i * (bw + gap);
                    int accent = a.accentColor() != 0 ? a.accentColor() : 0xFF60A5FA;
                    drawActionBtn(gg, bx, curY, bw, 17, a.label(), a.active(), accent, mouseX, mouseY, () -> handleActionClick(a, sel));
                }
                curY += 22;
            }

            if (sel.isBus()) {
                gg.drawString(font, "Priority: " + sel.priority(), dx, curY + 4, 0xFFE2E8F0, false);
                drawActionBtn(gg, dx + innerW - 56, curY, 26, 16, "P-", false, 0xFFF59E0B, mouseX, mouseY,
                        () -> ModNetwork.sendAdjustBusPriority(bp, sel.busDir(), -1));
                drawActionBtn(gg, dx + innerW - 26, curY, 26, 16, "P+", false, 0xFF34D399, mouseX, mouseY,
                        () -> ModNetwork.sendAdjustBusPriority(bp, sel.busDir(), 1));
                curY += 21;
            }

            gg.fill(dx, curY, dx + innerW, curY + 1, 0xFF334155);
            curY += 5;
            gg.drawString(font, fitText("Upgrades (" + sel.upgrades() + "/" + (sel.maxLevel() - 1) + ")", innerW), dx, curY, 0xFF93C5FD, false);
            curY += 11;

            // Row 1: Installed upgrade pills (click pill to retrieve 1)
            int maxSlots = Math.max(1, sel.maxLevel() - 1);
            int pillX = dx;
            for (int s = 0; s < maxSlots; s++) {
                boolean filled = s < sel.upgrades();
                gg.fill(pillX, curY, pillX + 20, curY + 20, filled ? 0xFF1E3A5F : 0xFF0B1120);
                gg.renderOutline(pillX, curY, 20, 20, filled ? 0xFF38BDF8 : 0xFF475569);
                if (filled) {
                    gg.renderItem(new ItemStack(ModItems.STORAGE_BUS_UPGRADE.get()), pillX + 2, curY + 2);
                    clickButtons.add(new ClickButton(pillX, curY, 20, 20,
                            () -> ModNetwork.sendRetrieveUpgrade(bp, sel.busDir(), false)));
                }
                pillX += 24;
            }
            curY += 24;

            // Row 2: Action buttons cleanly below pills (ZERO horizontal overflow!)
            int gap = 4;
            int w1 = Math.max(36, (innerW - gap * 2) / 3);
            drawActionBtn(gg, dx, curY, w1, 17, "+1", false, 0xFF10B981, mouseX, mouseY,
                    () -> ModNetwork.sendUpgradeFromInventory(bp, sel.busDir(), 1));
            drawActionBtn(gg, dx + w1 + gap, curY, w1, 17, "MAX", false, 0xFF38BDF8, mouseX, mouseY,
                    () -> ModNetwork.sendUpgradeFromInventory(bp, sel.busDir(), sel.maxLevel()));
            drawActionBtn(gg, dx + (w1 + gap) * 2, curY, innerW - (w1 + gap) * 2, 17, "TAKE ALL", false, 0xFFF59E0B, mouseX, mouseY,
                    () -> ModNetwork.sendRetrieveUpgrade(bp, sel.busDir(), true));
            curY += 21;

            if (sel.storageBus()) {
                gg.fill(dx, curY, dx + innerW, curY + 1, 0xFF334155);
                curY += 4;
                ContainerPreview sbInfo = findStorageBusPreview(sel.pipePos());
                String sbStatus = sbInfo != null && sbInfo.displayName() != null && !sbInfo.displayName().isEmpty()
                        ? sbInfo.displayName()
                        : "Storage Bus · Filter: None";
                gg.drawString(font, fitText(sbStatus, innerW), dx, curY, 0xFF34D399, false);
                curY += 11;
                int fGap = 4;
                int fw1 = Math.max(44, (innerW - fGap * 2) / 3);
                drawActionBtn(gg, dx, curY, fw1, 16, "SET FILTER", false, 0xFF10B981, mouseX, mouseY,
                        () -> ModNetwork.sendInstallFilterFromInventory(bp));
                drawActionBtn(gg, dx + fw1 + fGap, curY, fw1, 16, "EJECT", false, 0xFFF59E0B, mouseX, mouseY,
                        () -> ModNetwork.sendEjectFilterCard(bp));
                drawActionBtn(gg, dx + (fw1 + fGap) * 2, curY, innerW - (fw1 + fGap) * 2, 16, "RS MODE", false, 0xFF38BDF8, mouseX, mouseY,
                        () -> ModNetwork.sendCycleRedstoneMode(bp));
                curY += 20;
            }

            List<FormattedCharSequence> hintLines = font.split(
                    Component.literal(sel.storageBus()
                            ? "Click Upgrade or Filter Card in your bag below to plug directly into this Storage Bus."
                            : "Click an upgrade in your bag below to apply, or click a slot above to retrieve 1."),
                    innerW
            );
            for (int i = 0; i < Math.min(2, hintLines.size()); i++) {
                if (curY + 9 <= cfgDetailY + cfgDetailH - 2) {
                    gg.drawString(font, hintLines.get(i), dx, curY, 0xFF64748B, false);
                    curY += 10;
                }
            }
        }
        gg.disableScissor();

        renderPlayerInventory(gg, mouseX, mouseY);
    }

    private void renderPlayerInventory(GuiGraphics gg, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        Inventory inv = mc.player.getInventory();
        gg.fill(invBoxX, invBoxY, invBoxX + invBoxW, invBoxY + invBoxH, 0xFF0B1120);
        gg.renderOutline(invBoxX, invBoxY, invBoxW, invBoxH, 0xFF334155);
        gg.drawString(font, fitText("INVENTORY (Click Upgrade or Filter Card to apply)", invBoxW - 12), invBoxX + 6, invBoxY + 3, 0xFF94A3B8, false);

        RowEntry sel = (selectedRow >= 0 && selectedRow < rows.size()) ? rows.get(selectedRow) : null;

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int slotIdx = 9 + row * 9 + col;
                drawInvSlot(gg, inv.getItem(slotIdx), invX + col * invSlotSize, invY + row * invSlotSize, mouseX, mouseY, sel);
            }
        }
        int hotY = invY + 3 * invSlotSize + 4;
        for (int col = 0; col < 9; col++) {
            drawInvSlot(gg, inv.getItem(col), invX + col * invSlotSize, hotY, mouseX, mouseY, sel);
        }
    }

    private void drawInvSlot(GuiGraphics gg, ItemStack stack, int x, int y, int mx, int my, RowEntry sel) {
        boolean isUpgrade = !stack.isEmpty() && stack.is(ModItems.STORAGE_BUS_UPGRADE.get());
        boolean isFilter = !stack.isEmpty() && stack.is(ModItems.FILTER_CARD.get());
        boolean hover = inRect(mx, my, x, y, invSlotSize - 1, invSlotSize - 1);
        int border = isUpgrade ? 0xFF38BDF8 : (isFilter ? 0xFF10B981 : 0xFF334155);
        gg.fill(x, y, x + invSlotSize - 1, y + invSlotSize - 1, hover ? 0xFF1E3A5F : 0xFF111827);
        gg.renderOutline(x, y, invSlotSize - 1, invSlotSize - 1, border);
        if (!stack.isEmpty()) {
            gg.renderItem(stack, x + 1, y + 1);
            gg.renderItemDecorations(font, stack, x + 1, y + 1);
            if (sel != null) {
                BlockPos bp = new BlockPos(sel.pipePos().x(), sel.pipePos().y(), sel.pipePos().z());
                if (isUpgrade) {
                    clickButtons.add(new ClickButton(x, y, invSlotSize - 1, invSlotSize - 1,
                            () -> ModNetwork.sendUpgradeFromInventory(bp, sel.busDir(), 1)));
                } else if (isFilter && sel.storageBus()) {
                    clickButtons.add(new ClickButton(x, y, invSlotSize - 1, invSlotSize - 1,
                            () -> ModNetwork.sendInstallFilterFromInventory(bp)));
                }
            }
        }
    }

    private ContainerPreview findStorageBusPreview(PipePos pos) {
        String key = "sb:" + pos.x() + "," + pos.y() + "," + pos.z();
        for (ContainerPreview c : snapshot.containers()) {
            if (key.equals(c.structureId())) {
                return c;
            }
        }
        return null;
    }

    // =========================================================================
    // TAB 3: DIAGNOSTICS (Wrapped Deadlocks + Wrapped Scrollable Network Log)
    // =========================================================================
    private void renderDiagnosticsTab(GuiGraphics gg, int mouseX, int mouseY) {
        gg.drawString(font, "DEADLOCK & PIPELINE HEALTH (" + snapshot.issues().size() + ")", issueListX, issueListY - 12, 0xFFF8FAFC, false);
        gg.fill(issueListX, issueListY, issueListX + issueListW, issueListY + issueListH, 0xFF0B1120);
        gg.renderOutline(issueListX, issueListY, issueListW, issueListH, 0xFF334155);

        if (snapshot.issues().isEmpty()) {
            lastIssueMaxScroll = 0;
            issueScroll = 0;
            gg.drawString(font, "All clear — zero deadlocks or bottlenecks detected.", issueListX + 10, issueListY + 12, 0xFF34D399, false);
        } else {
            int issueWrapW = Math.max(80, issueListW - 76);
            List<List<FormattedCharSequence>> wrappedIssues = new ArrayList<>(snapshot.issues().size());
            int totalIssueH = 4;
            for (DeadlockIssue issue : snapshot.issues()) {
                List<FormattedCharSequence> lines = font.split(Component.literal(issue.message()), issueWrapW);
                wrappedIssues.add(lines);
                totalIssueH += Math.max(26, 15 + lines.size() * LINE_H + 4);
            }

            int innerIH = issueListH - 2;
            lastIssueMaxScroll = Math.max(0, totalIssueH - innerIH);
            issueScroll = Math.max(0, Math.min(issueScroll, lastIssueMaxScroll));

            gg.enableScissor(issueListX + 1, issueListY + 1, issueListX + issueListW - 7, issueListY + issueListH - 1);
            int curY = issueListY + 2 - issueScroll;
            for (int i = 0; i < snapshot.issues().size(); i++) {
                DeadlockIssue issue = snapshot.issues().get(i);
                List<FormattedCharSequence> lines = wrappedIssues.get(i);
                int rowH = Math.max(24, 15 + lines.size() * LINE_H + 2);
                if (curY + rowH >= issueListY + 1 && curY <= issueListY + issueListH - 1) {
                    int col = severityColor(issue.severity());
                    gg.fill(issueListX + 2, curY, issueListX + issueListW - 8, curY + rowH - 2, i == selectedIssue ? 0xFF1E293B : 0xFF0F172A);
                    gg.fill(issueListX + 2, curY, issueListX + 5, curY + rowH - 2, col);
                    gg.drawString(font, "[" + issue.severity().name() + "] " + issue.code(), issueListX + 10, curY + 3, col, false);
                    for (int li = 0; li < lines.size(); li++) {
                        gg.drawString(font, lines.get(li), issueListX + 10, curY + 14 + li * LINE_H, 0xFFCBD5E1, false);
                    }

                    int vx = issueListX + issueListW - 58;
                    int vy = curY + (rowH - 19) / 2;
                    final int idx = i;
                    if (vy + 17 >= issueListY + 1 && vy <= issueListY + issueListH - 1) {
                        drawActionBtn(gg, vx, vy, 46, 17, "VIEW", i == selectedIssue, col, mouseX, mouseY, () -> {
                            selectedIssue = idx;
                            highlightedDeadlockPositions.clear();
                            highlightedDeadlockPositions.addAll(issue.affectedPositions());
                            activeTab = Tab.PREVIEW;
                        });
                    }
                }
                curY += rowH + 2;
            }
            gg.disableScissor();
            drawScrollbar(gg, issueListX + issueListW - 5, issueListY + 2, 3, innerIH - 2, issueScroll, lastIssueMaxScroll, totalIssueH);
        }

        // Per-Network Log header + filters
        int lyHeader = logListY - 17;
        gg.drawString(font, "LOG", logListX, lyHeader + 4, 0xFFF8FAFC, false);
        int fx = logListX + 28;
        fx = drawFilterChip(gg, fx, lyHeader, "ALL", LogFilter.ALL, 0xFF94A3B8, mouseX, mouseY);
        fx = drawFilterChip(gg, fx, lyHeader, "INFO", LogFilter.INFO, 0xFF38BDF8, mouseX, mouseY);
        fx = drawFilterChip(gg, fx, lyHeader, "WARN", LogFilter.WARNING, 0xFFF59E0B, mouseX, mouseY);
        drawFilterChip(gg, fx, lyHeader, "DEADLOCK", LogFilter.DEADLOCK, 0xFFEF4444, mouseX, mouseY);

        drawActionBtn(gg, logListX + logListW - 48, lyHeader, 48, 14, "CLEAR", false, 0xFFEF4444, mouseX, mouseY, () -> {
            if (!snapshot.nodes().isEmpty()) {
                PipePos p = snapshot.nodes().get(0).pos();
                ModNetwork.sendClearNetworkLog(new BlockPos(p.x(), p.y(), p.z()));
            }
        });

        gg.fill(logListX, logListY, logListX + logListW, logListY + logListH, 0xFF0B1120);
        gg.renderOutline(logListX, logListY, logListW, logListH, 0xFF334155);

        List<NetworkLogEntry> filtered = filteredLogs();
        if (filtered.isEmpty()) {
            lastLogMaxScroll = 0;
            logScroll = 0;
            gg.drawString(font, "No log entries for this filter.", logListX + 8, logListY + 8, 0xFF64748B, false);
            return;
        }

        int logWrapW = Math.max(80, logListW - 18);
        List<List<FormattedCharSequence>> wrappedLogs = new ArrayList<>(filtered.size());
        int totalLogH = 6;
        for (NetworkLogEntry e : filtered) {
            String ts = TIME_FMT.format(Instant.ofEpochMilli(e.epochMillis()));
            String raw = "[" + ts + "] [" + e.source() + "] " + e.message();
            List<FormattedCharSequence> lines = font.split(Component.literal(raw), logWrapW);
            wrappedLogs.add(lines);
            totalLogH += lines.size() * LINE_H + 3;
        }

        int innerLH = logListH - 2;
        lastLogMaxScroll = Math.max(0, totalLogH - innerLH);
        logScroll = Math.max(0, Math.min(logScroll, lastLogMaxScroll));

        gg.enableScissor(logListX + 1, logListY + 1, logListX + logListW - 7, logListY + logListH - 1);
        int ly = logListY + 3 - logScroll;
        for (int i = 0; i < filtered.size(); i++) {
            NetworkLogEntry e = filtered.get(i);
            List<FormattedCharSequence> lines = wrappedLogs.get(i);
            int entryH = lines.size() * LINE_H + 3;
            if (ly + entryH >= logListY + 1 && ly <= logListY + logListH - 1) {
                int col = severityColor(e.severity());
                for (int li = 0; li < lines.size(); li++) {
                    gg.drawString(font, lines.get(li), logListX + 6, ly + li * LINE_H, col, false);
                }
            }
            ly += entryH;
        }
        gg.disableScissor();
        drawScrollbar(gg, logListX + logListW - 5, logListY + 2, 3, innerLH - 2, logScroll, lastLogMaxScroll, totalLogH);
    }

    private void drawScrollbar(GuiGraphics gg, int x, int y, int w, int h, int scroll, int maxScroll, int contentH) {
        if (maxScroll <= 0 || h <= 0 || contentH <= 0) {
            return;
        }
        gg.fill(x, y, x + w, y + h, 0xFF1E293B);
        int thumbH = Math.max(16, (int) ((double) h * h / contentH));
        int thumbY = y + (int) ((double) scroll / maxScroll * (h - thumbH));
        gg.fill(x, thumbY, x + w, thumbY + thumbH, 0xFF64748B);
    }

    private String fitText(String text, int maxWidth) {
        if (text == null || maxWidth <= 8) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        int dotsW = font.width("...");
        if (maxWidth <= dotsW) {
            return "";
        }
        return font.plainSubstrByWidth(text, maxWidth - dotsW) + "...";
    }

    private List<NetworkLogEntry> filteredLogs() {
        List<NetworkLogEntry> out = new ArrayList<>();
        for (NetworkLogEntry e : snapshot.logs()) {
            boolean match = switch (logFilter) {
                case ALL -> true;
                case INFO -> e.severity() == DeadlockIssue.Severity.INFO;
                case WARNING -> e.severity() == DeadlockIssue.Severity.WARNING;
                case DEADLOCK -> e.severity() == DeadlockIssue.Severity.DEADLOCK;
            };
            if (match) {
                out.add(e);
            }
        }
        return out;
    }

    private int drawFilterChip(GuiGraphics gg, int x, int y, String text, LogFilter f, int accent, int mx, int my) {
        int w = font.width(text) + 10;
        drawActionBtn(gg, x, y, w, 14, text, logFilter == f, accent, mx, my, () -> {
            logFilter = f;
            logScroll = 0;
        });
        return x + w + 4;
    }

    private void drawActionBtn(GuiGraphics gg, int x, int y, int w, int h, String text, boolean active, int accent, int mx, int my, Runnable onClick) {
        boolean hover = inRect(mx, my, x, y, w, h);
        int bg = active ? 0xFF1E3A5F : (hover ? 0xFF334155 : 0xFF1E293B);
        gg.fill(x, y, x + w, y + h, bg);
        gg.renderOutline(x, y, w, h, active ? accent : 0xFF475569);
        String label = fitText(text, Math.max(8, w - 4));
        int tx = x + (w - font.width(label)) / 2;
        int ty = y + (h - 8) / 2;
        gg.drawString(font, label, tx, ty, active ? accent : 0xFFE2E8F0, false);
        clickButtons.add(new ClickButton(x, y, w, h, onClick));
    }

    private void handleActionClick(PreviewAction action, RowEntry sel) {
        if (actionHandler != null) {
            actionHandler.onAction(action.id(), sel.pipePos(), sel.busDir());
            return;
        }
        if ("easypipeproductcore".equals(snapshot.providerId()) && sel.isBus()) {
            BlockPos bp = new BlockPos(sel.pipePos().x(), sel.pipePos().y(), sel.pipePos().z());
            switch (action.id()) {
                case "bus_export" -> ModNetwork.sendSetBusMode(bp, sel.busDir(), FaceState.EXPORT);
                case "bus_import" -> ModNetwork.sendSetBusMode(bp, sel.busDir(), FaceState.IMPORT);
                case "bus_disabled" -> ModNetwork.sendSetBusMode(bp, sel.busDir(), FaceState.DISABLED);
                default -> {
                }
            }
        }
    }

    private void triggerRefresh() {
        if (!snapshot.nodes().isEmpty() && "easypipeproductcore".equals(snapshot.providerId())) {
            PipePos p = snapshot.nodes().get(0).pos();
            ModNetwork.sendRefreshPreview(new BlockPos(p.x(), p.y(), p.z()));
        }
    }

    private static int severityColor(DeadlockIssue.Severity s) {
        return switch (s) {
            case DEADLOCK -> 0xFFEF4444;
            case WARNING -> 0xFFF59E0B;
            default -> 0xFF60A5FA;
        };
    }

    private static BlockState applyStateProperties(BlockState base, Map<String, String> props) {
        if (props == null || props.isEmpty()) {
            return base;
        }
        BlockState current = base;
        for (Map.Entry<String, String> entry : props.entrySet()) {
            Property<?> prop = current.getBlock().getStateDefinition().getProperty(entry.getKey());
            if (prop != null) {
                current = setPropertyUnchecked(current, prop, entry.getValue());
            }
        }
        return current;
    }

    private static <T extends Comparable<T>> BlockState setPropertyUnchecked(BlockState state, Property<T> prop, String rawValue) {
        Optional<T> parsed = prop.getValue(rawValue);
        return parsed.map(v -> state.setValue(prop, v)).orElse(state);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = clickButtons.size() - 1; i >= 0; i--) {
                ClickButton b = clickButtons.get(i);
                if (inRect(mouseX, mouseY, b.x(), b.y(), b.w(), b.h())) {
                    b.action().run();
                    return true;
                }
            }
            if (activeTab == Tab.PREVIEW && inRect(mouseX, mouseY, viewX, viewY, viewW, viewH)) {
                dragging = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            dragging = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging && button == 0 && activeTab == Tab.PREVIEW) {
            yaw += (float) dragX * 0.65F;
            pitch = Math.max(-85.0F, Math.min(85.0F, pitch + (float) dragY * 0.65F));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int delta = (int) Math.round(-scrollY * SCROLL_STEP);
        if (activeTab == Tab.PREVIEW && inRect(mouseX, mouseY, viewX, viewY, viewW, viewH)) {
            zoom = Math.max(6.0F, Math.min(72.0F, zoom + (float) scrollY * 3.0F));
            return true;
        }
        if (activeTab == Tab.CONFIGURATION && inRect(mouseX, mouseY, cfgListX, cfgListY, cfgListW, cfgListH)) {
            scrollOffset = Math.max(0, Math.min(lastCfgMaxScroll, scrollOffset + delta));
            return true;
        }
        if (activeTab == Tab.DIAGNOSTICS) {
            if (inRect(mouseX, mouseY, issueListX, issueListY, issueListW, issueListH)) {
                issueScroll = Math.max(0, Math.min(lastIssueMaxScroll, issueScroll + delta));
                return true;
            }
            if (inRect(mouseX, mouseY, logListX, logListY, logListW, logListH)) {
                logScroll = Math.max(0, Math.min(lastLogMaxScroll, logScroll + delta));
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
