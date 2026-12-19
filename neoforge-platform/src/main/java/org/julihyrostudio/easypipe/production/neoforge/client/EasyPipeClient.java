package org.julihyrostudio.easypipe.production.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.julihyrostudio.easypipe.production.api.ModInfo;
import org.julihyrostudio.easypipe.production.api.math.Box3D;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.neoforge.block.EasyPipeBlock;
import org.julihyrostudio.easypipe.production.neoforge.block.PipeBlockEntity;
import org.julihyrostudio.easypipe.production.neoforge.network.ModNetwork;
import org.julihyrostudio.easypipe.production.neoforge.registry.ModItems;
import org.julihyrostudio.easypipe.production.shared.hitbox.PipeHitboxResolver;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = ModInfo.MOD_ID, value = Dist.CLIENT)
public final class EasyPipeClient {
    private static final double MAX_RENDER_DIST_SQ = 48.0 * 48.0;
    private static final PipeDir[] DIRS = PipeDir.values();

    private EasyPipeClient() {
    }

    private static boolean isKeyHeld(KeyMapping mapping) {
        Minecraft mc = Minecraft.getInstance();
        long window = mc.getWindow().getWindow();
        InputConstants.Key key = mapping.getKey();
        if (key.getType() == InputConstants.Type.KEYSYM) {
            int code = key.getValue();
            if (InputConstants.isKeyDown(window, code)) {
                return true;
            }
            // Accept right Shift / right Ctrl too when default Left Shift / Left Ctrl is bound
            if (code == GLFW.GLFW_KEY_LEFT_SHIFT) {
                return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
            }
            if (code == GLFW.GLFW_KEY_LEFT_CONTROL) {
                return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
            }
            return false;
        }
        return mapping.isDown();
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof PipeBlockEntity be)) {
            return;
        }
        // Let Upgrade item always pass straight through to EasyPipeBlock.useItemOn
        if (event.getItemStack().is(ModItems.STORAGE_BUS_UPGRADE.get())) {
            return;
        }

        boolean inspectHeld = isKeyHeld(ModKeyMappings.INSPECT);
        boolean networkHeld = isKeyHeld(ModKeyMappings.INSPECT_NETWORK);
        boolean toggleHeld = isKeyHeld(ModKeyMappings.TOGGLE_BUS);

        PipeHitboxResolver.HitResult hit = EasyPipeBlock.raycastSubHitbox(event.getEntity(), event.getPos(), be);
        PipeDir face = (hit != null && !hit.isCore()) ? hit.face() : null;

        // 1. Shift + Ctrl + Right-Click -> Inspect ENTIRE PipeNetwork
        if (inspectHeld && networkHeld) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            ModNetwork.sendActionToServer("INSPECT_NETWORK", event.getPos(), face);
            return;
        }

        // 2. Ctrl + Right-Click -> Inspect single Storage Bus or Pipe node
        if (inspectHeld) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            ModNetwork.sendActionToServer("INSPECT_NODE", event.getPos(), face);
            return;
        }

        // 3. Shift + Right-Click -> Toggle Storage Bus mode (EXPORT -> IMPORT -> DISABLED)
        if (toggleHeld && face != null && be.getFaceState(face).isContainerBus()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            ModNetwork.sendActionToServer("TOGGLE_BUS", event.getPos(), face);
        }
    }

    @SubscribeEvent
    public static void onRenderWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        long gameTime = mc.level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        ItemRenderer itemRenderer = mc.getItemRenderer();

        // 1. Render moving item bundles smoothly with client lerp
        for (ClientBundleTracker.RenderBundle bundle : ClientBundleTracker.activeBundles()) {
            double[] pos = bundle.interpolate(gameTime, partial);
            double dx = pos[0] - cam.x;
            double dy = pos[1] - cam.y;
            double dz = pos[2] - cam.z;
            if (dx * dx + dy * dy + dz * dz > MAX_RENDER_DIST_SQ) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(bundle.itemId());
            if (id == null) {
                continue;
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            ItemStack renderStack = new ItemStack(item, 1);

            poseStack.pushPose();
            poseStack.translate(dx, dy, dz);
            poseStack.scale(0.35F, 0.35F, 0.35F);
            itemRenderer.renderStatic(
                    renderStack, ItemDisplayContext.FIXED, 15728880,
                    OverlayTexture.NO_OVERLAY, poseStack, buffers, mc.level, 0
            );
            poseStack.popPose();
        }

        // 2. Render distinct color outlines on UPGRADED pipes and UPGRADED Storage Buses
        VertexConsumer lineConsumer = buffers.getBuffer(RenderType.lines());
        int camChunkX = ((int) Math.floor(cam.x)) >> 4;
        int camChunkZ = ((int) Math.floor(cam.z)) >> 4;
        for (int cx = camChunkX - 2; cx <= camChunkX + 2; cx++) {
            for (int cz = camChunkZ - 2; cz <= camChunkZ + 2; cz++) {
                if (!mc.level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = mc.level.getChunk(cx, cz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof PipeBlockEntity pipeBe)) {
                        continue;
                    }
                    BlockPos pos = pipeBe.getBlockPos();
                    double ox = pos.getX() - cam.x;
                    double oy = pos.getY() - cam.y;
                    double oz = pos.getZ() - cam.z;
                    if (ox * ox + oy * oy + oz * oz > MAX_RENDER_DIST_SQ) {
                        continue;
                    }

                    int pipeUp = pipeBe.getPipeUpgrades();
                    if (pipeUp > 0) {
                        float[] rgb = upgradeColor(pipeUp);
                        Box3D b = PipeHitboxResolver.CORE_BOX;
                        AABB box = new AABB(
                                ox + b.minX() - 0.01, oy + b.minY() - 0.01, oz + b.minZ() - 0.01,
                                ox + b.maxX() + 0.01, oy + b.maxY() + 0.01, oz + b.maxZ() + 0.01
                        );
                        LevelRenderer.renderLineBox(poseStack, lineConsumer, box, rgb[0], rgb[1], rgb[2], 1.0F);
                    }

                    for (PipeDir dir : DIRS) {
                        if (!pipeBe.getFaceState(dir).isContainerBus()) {
                            continue;
                        }
                        int busUp = pipeBe.getBusUpgrades(dir);
                        if (busUp <= 0) {
                            continue;
                        }
                        float[] rgb = upgradeColor(busUp);
                        Box3D b = PipeHitboxResolver.plateBox(dir);
                        AABB box = new AABB(
                                ox + b.minX() - 0.01, oy + b.minY() - 0.01, oz + b.minZ() - 0.01,
                                ox + b.maxX() + 0.01, oy + b.maxY() + 0.01, oz + b.maxZ() + 0.01
                        );
                        LevelRenderer.renderLineBox(poseStack, lineConsumer, box, rgb[0], rgb[1], rgb[2], 1.0F);
                    }
                }
            }
        }
    }

    private static float[] upgradeColor(int upgrades) {
        return switch (upgrades) {
            case 1 -> new float[]{0.30F, 0.90F, 0.55F}; // Lv.2: emerald green
            case 2 -> new float[]{0.25F, 0.72F, 1.00F}; // Lv.3: sky blue
            case 3 -> new float[]{0.85F, 0.45F, 1.00F}; // Lv.4: amethyst purple
            default -> new float[]{1.00F, 0.78F, 0.15F}; // Lv.5 MAX: radiant gold
        };
    }
}
