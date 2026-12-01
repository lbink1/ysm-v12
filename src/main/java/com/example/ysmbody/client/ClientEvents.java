package com.example.ysmbody.client;

import com.example.ysmbody.YsmBodyMod;
import com.example.ysmbody.data.BodyContents;
import com.example.ysmbody.data.PlayerBodyAttachment;
import com.example.ysmbody.logic.YsmBridge;
import com.example.ysmbody.network.PurchaseBodyPayload;
import com.example.ysmbody.network.RequestShopStatePayload;
import com.example.ysmbody.network.RestoreEquippedBodyPayload;
import com.example.ysmbody.network.UpdateArmorStandPosePayload;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.SlimeModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.Optional;

@EventBusSubscriber(modid = YsmBodyMod.MODID, value = Dist.CLIENT)
public class ClientEvents {
    private static final ResourceLocation SLIME_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/slime/slime.png");
    private static SlimeModel<Slime> slimeOuterModel;
    private static SlimeModel<Slime> slimeInnerModel;

    private static Button ysmShopActionButton;
    private static Button ysmFreezePoseButton;
    private static Button invBodyButton;
    private static Button invShopButton;

    private static String selectedModelId = "";
    private static String selectedTextureId = "-";
    private static String selectedDisplayName = "";
    private static String lastActionName = "idle";
    private static int actionStartTick = 0;

    public static final KeyMapping KEY_BODY_MENU = new KeyMapping(
            "key.ysmbody.open_body_menu",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B,
            "key.categories.ysmbody"
    );

    @EventBusSubscriber(modid = YsmBodyMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(YsmBodyMod.BODY_ENTITY.get(), BodyEntityRenderer::new);
        }

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(KEY_BODY_MENU);
        }
    }

    private static boolean isYsmMainOrPreviewScreen(Screen screen) {
        if (screen == null) return false;
        String name = screen.getClass().getName();
        return name.equals("com.elfmcys.yesstevemodel.O0o0Oo0Oo0Ooo0oO000o0OOO")
                || name.equals("com.elfmcys.yesstevemodel.OoO0O0O00OO00oooO0OOOoOO");
    }

    private static boolean isAnyYsmScreen(Screen screen) {
        if (screen == null) return false;
        String name = screen.getClass().getName();
        return name.startsWith("com.elfmcys.yesstevemodel.") && !name.contains("ysmbody");
    }

    private static void openNativeYsmScreen() {
        try {
            Class<?> cls = Class.forName("com.elfmcys.yesstevemodel.O0o0Oo0Oo0Ooo0oO000o0OOO");
            Screen ysmScreen = (Screen) cls.getDeclaredConstructor().newInstance();
            Minecraft.getInstance().setScreen(ysmScreen);
        } catch (Throwable ignored) {
        }
    }

    private static boolean clientHasWonderTotem(Player player) {
        if (player == null) return false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(YsmBodyMod.WONDER_TOTEM.get())) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        while (KEY_BODY_MENU.consumeClick()) {
            Minecraft.getInstance().setScreen(new BodyStatusScreen());
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            if (ClientPacketHandler.editingArmorStandId >= 0 && isAnyYsmScreen(mc.screen)) {
                // While configuring an ArmorStand in YSM's native action screen, mirror the stand's model so YSM's action list matches it
                YsmBridge.enforceClientPlayerYsm(mc.player, ClientPacketHandler.editingStandModelId, ClientPacketHandler.editingStandTextureId);
                String curAnim = YsmBridge.getClientPlayerCurrentAnim(mc.player);
                if (!curAnim.equals(lastActionName)) {
                    lastActionName = curAnim;
                    actionStartTick = mc.player.tickCount;
                }
            } else {
                if (ClientPacketHandler.editingArmorStandId >= 0 && !isAnyYsmScreen(mc.screen)) {
                    ClientPacketHandler.editingArmorStandId = -1;
                    PacketDistributor.sendToServer(new RestoreEquippedBodyPayload());
                }
                // Lock client player's own YSM model to their actually possessed body
                PlayerBodyAttachment att = mc.player.getData(YsmBodyMod.PLAYER_BODY);
                if (att.hasBody()) {
                    BodyContents worn = att.getEquippedBody().get(YsmBodyMod.BODY_CONTENTS.get());
                    if (worn != null) {
                        YsmBridge.enforceClientPlayerYsm(mc.player, worn.modelId(), worn.textureId());
                    }
                } else {
                    YsmBridge.enforceClientPlayerYsm(mc.player, "default", "-");
                }
            }
        }

        if (mc.player != null && isYsmMainOrPreviewScreen(mc.screen)) {
            YsmBridge.SelectedModelInfo subInfo = YsmBridge.extractFromPreviewSubScreen(mc.screen);
            if (subInfo != null) {
                selectedModelId = subInfo.modelId();
                selectedTextureId = subInfo.textureId();
                if (selectedDisplayName.isEmpty() || selectedDisplayName.equals(selectedModelId)) {
                    selectedDisplayName = formatModelName(subInfo.modelId());
                }
            } else {
                boolean stillVisible = false;
                YsmBridge.SelectedModelInfo firstVisible = null;
                for (GuiEventListener child : mc.screen.children()) {
                    YsmBridge.SelectedModelInfo info = YsmBridge.extractFromModelCardWidget(child);
                    if (info != null) {
                        if (firstVisible == null) firstVisible = info;
                        if (info.modelId().equals(selectedModelId)) {
                            stillVisible = true;
                            break;
                        }
                    }
                }
                if (!stillVisible && firstVisible != null) {
                    selectedModelId = firstVisible.modelId();
                    selectedTextureId = firstVisible.textureId();
                    selectedDisplayName = firstVisible.displayName();
                }
            }
            updateYsmOverlayButton();
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !mc.player.getData(YsmBodyMod.PLAYER_BODY).hasBody()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderArm(RenderArmEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !mc.player.getData(YsmBodyMod.PLAYER_BODY).hasBody()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
        if (!att.hasBody()) {
            event.setCanceled(true);
            Minecraft mc = Minecraft.getInstance();
            if (slimeOuterModel == null) {
                slimeOuterModel = new SlimeModel<>(mc.getEntityModels().bakeLayer(ModelLayers.SLIME_OUTER));
                slimeInnerModel = new SlimeModel<>(mc.getEntityModels().bakeLayer(ModelLayers.SLIME));
            }

            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            float yaw = player.yBodyRot;
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
            poseStack.scale(-0.45F, -0.45F, 0.45F);
            poseStack.translate(0.0, -1.501, 0.0);

            VertexConsumer innerVc = event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(SLIME_TEXTURE));
            slimeInnerModel.renderToBuffer(poseStack, innerVc, event.getPackedLight(), OverlayTexture.NO_OVERLAY);

            VertexConsumer outerVc = event.getMultiBufferSource().getBuffer(RenderType.entityTranslucent(SLIME_TEXTURE));
            slimeOuterModel.renderToBuffer(poseStack, outerVc, event.getPackedLight(), OverlayTexture.NO_OVERLAY);

            poseStack.popPose();
        }
    }

    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (event.getEntity() instanceof ArmorStand stand) {
            ClientPacketHandler.StandRenderInfo info = ClientPacketHandler.armorStandData.get(stand.getId());
            if (info != null && !info.bodyStack().isEmpty()) {
                BodyContents contents = info.bodyStack().get(YsmBodyMod.BODY_CONTENTS.get());
                if (contents != null) {
                    event.setCanceled(true);
                    String animName = info.animName();
                    int frameTick = info.frameTick();
                    boolean crouch = "sneak".equals(animName);
                    float headYaw = stand.getHeadPose().getY();
                    float headPitch = stand.getHeadPose().getX();

                    YsmDummyRenderer.renderYsmModel(
                            "stand_" + stand.getId(),
                            contents,
                            stand.getYRot(),
                            headYaw,
                            headPitch,
                            crouch,
                            animName,
                            true,
                            frameTick,
                            0.0F,
                            event.getPoseStack(),
                            event.getMultiBufferSource(),
                            event.getPackedLight()
                    );
                }
            }
        }
    }

    private static void triggerPurchaseAction() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || selectedModelId == null || selectedModelId.isEmpty()) return;

        boolean alreadyOwned = ClientPacketHandler.clientPurchasedOwners.containsKey(selectedModelId);
        boolean hasWonder = clientHasWonderTotem(mc.player);

        if (!alreadyOwned || hasWonder) {
            String nameToUse = selectedDisplayName.isEmpty() ? formatModelName(selectedModelId) : selectedDisplayName;
            PacketDistributor.sendToServer(new PurchaseBodyPayload(selectedModelId, selectedTextureId, nameToUse, alreadyOwned && hasWonder));
        }
    }

    private static void triggerFreezeArmorStandFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || ClientPacketHandler.editingArmorStandId < 0) return;

        String currentAnim = YsmBridge.getClientPlayerCurrentAnim(mc.player);
        int elapsedFrames = Math.max(1, mc.player.tickCount - actionStartTick);
        if ("idle".equals(currentAnim)) {
            elapsedFrames = 0;
        }
        PacketDistributor.sendToServer(new UpdateArmorStandPosePayload(
                ClientPacketHandler.editingArmorStandId,
                currentAnim,
                elapsedFrames,
                ClientPacketHandler.editingStandYaw,
                false
        ));
        ClientPacketHandler.editingArmorStandId = -1;
        mc.setScreen(null);
        PacketDistributor.sendToServer(new RestoreEquippedBodyPayload());
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        invBodyButton = null;
        invShopButton = null;
        ysmShopActionButton = null;
        ysmFreezePoseButton = null;

        if (screen instanceof InventoryScreen invScreen) {
            int left = invScreen.getGuiLeft();
            int top = invScreen.getGuiTop();
            invBodyButton = Button.builder(Component.literal("身体"), b ->
                    Minecraft.getInstance().setScreen(new BodyStatusScreen())
            ).bounds(left + 76, top + 61, 28, 16).build();

            invShopButton = Button.builder(Component.literal("商店"), b ->
                    openNativeYsmScreen()
            ).bounds(left + 106, top + 61, 28, 16).build();

            event.addListener(invBodyButton);
            event.addListener(invShopButton);
        } else if (isAnyYsmScreen(screen) && ClientPacketHandler.editingArmorStandId >= 0) {
            // Requirement 1: Add ONLY a "定格" (Freeze Frame) button directly on YSM's native action screen!
            Minecraft mc = Minecraft.getInstance();
            lastActionName = mc.player != null ? YsmBridge.getClientPlayerCurrentAnim(mc.player) : "idle";
            actionStartTick = mc.player != null ? mc.player.tickCount : 0;

            int btnW = 88;
            int btnX = (screen.width - btnW) / 2;
            int btnY = screen.height - 34;
            ysmFreezePoseButton = Button.builder(Component.literal("§b§l定格此帧"), b -> triggerFreezeArmorStandFrame())
                    .bounds(btnX, btnY, btnW, 22)
                    .build();
            event.addListener(ysmFreezePoseButton);
        } else if (isYsmMainOrPreviewScreen(screen)) {
            PacketDistributor.sendToServer(new RequestShopStatePayload());

            for (GuiEventListener child : screen.children()) {
                YsmBridge.SelectedModelInfo info = YsmBridge.extractFromModelCardWidget(child);
                if (info != null) {
                    if (selectedModelId.isEmpty()) {
                        selectedModelId = info.modelId();
                        selectedTextureId = info.textureId();
                        selectedDisplayName = info.displayName();
                    }
                    break;
                }
            }

            int btnW = 152;
            int btnX = screen.width - btnW - 8;
            int btnY = 6;
            ysmShopActionButton = Button.builder(Component.literal("§b§l★ 免费领取此身体"), b -> triggerPurchaseAction())
                    .bounds(btnX, btnY, btnW, 20)
                    .build();
            event.addListener(ysmShopActionButton);
            updateYsmOverlayButton();
        }
    }

    @SubscribeEvent
    public static void onScreenClose(ScreenEvent.Closing event) {
        if (isAnyYsmScreen(event.getScreen())) {
            ysmShopActionButton = null;
            ysmFreezePoseButton = null;
            ClientPacketHandler.editingArmorStandId = -1;
            PacketDistributor.sendToServer(new RestoreEquippedBodyPayload());
        }
    }

    private static String formatModelName(String rawId) {
        if (rawId == null || rawId.isEmpty()) return "未选择模型";
        int idx = rawId.lastIndexOf('/');
        if (idx < 0) idx = rawId.lastIndexOf(':');
        return idx >= 0 ? rawId.substring(idx + 1) : rawId;
    }

    private static void updateYsmOverlayButton() {
        if (ysmShopActionButton == null) return;
        if (selectedModelId == null || selectedModelId.isEmpty()) {
            ysmShopActionButton.setMessage(Component.literal("§7请点击左侧模型卡片"));
            ysmShopActionButton.active = false;
            return;
        }
        String owner = ClientPacketHandler.clientPurchasedOwners.get(selectedModelId);
        Minecraft mc = Minecraft.getInstance();
        boolean hasWonder = clientHasWonderTotem(mc.player);

        if (owner != null && !owner.isEmpty()) {
            if (hasWonder) {
                // Player secretly possesses Wonder Totem -> unlock purchase option without naming the item!
                if (ClientPacketHandler.clientHasFreeQuota) {
                    ysmShopActionButton.setMessage(Component.literal("§d§l★ 免费领取此身体 (首具免费)"));
                } else {
                    ysmShopActionButton.setMessage(Component.literal("§d§l购买此身体 (" + ClientPacketHandler.clientCurrentPrice + " 绿宝石)"));
                }
                ysmShopActionButton.active = true;
            } else {
                // Normal players see standard locked state with ZERO hint of Wonder Totem
                ysmShopActionButton.setMessage(Component.literal("§c" + owner + " 已购买此身体"));
                ysmShopActionButton.active = false;
            }
        } else if (ClientPacketHandler.clientHasFreeQuota) {
            ysmShopActionButton.setMessage(Component.literal("§b§l★ 免费领取此身体 (首具免费)"));
            ysmShopActionButton.active = true;
        } else {
            ysmShopActionButton.setMessage(Component.literal("§a§l购买此身体 (" + ClientPacketHandler.clientCurrentPrice + " 绿宝石)"));
            ysmShopActionButton.active = true;
        }
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        GuiGraphics graphics = event.getGuiGraphics();

        if (isAnyYsmScreen(screen) && ClientPacketHandler.editingArmorStandId >= 0) {
            if (ysmFreezePoseButton != null) {
                ysmFreezePoseButton.render(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
            }
        } else if (isYsmMainOrPreviewScreen(screen)) {
            int barW = 240;
            int barX = screen.width - barW - 166;
            if (barX < 4) barX = 4;
            graphics.fill(barX, 6, barX + barW, 26, 0xDD121622);
            graphics.renderOutline(barX, 6, barW, 20, 0xFF55AAFF);

            String modelLabel = selectedDisplayName.isEmpty() ? formatModelName(selectedModelId) : selectedDisplayName;
            String priceText = ClientPacketHandler.clientHasFreeQuota
                    ? "§b首具免费"
                    : ("§a" + ClientPacketHandler.clientCurrentPrice + "绿宝石");
            graphics.drawString(mc.font, "§f选中: §e" + modelLabel + " §7| " + priceText, barX + 6, 12, 0xFFFFFF);

            if (ysmShopActionButton != null) {
                ysmShopActionButton.render(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
            }
        } else if (screen instanceof InventoryScreen invScreen) {
            if (invBodyButton != null) {
                invBodyButton.render(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
            }
            if (invShopButton != null) {
                invShopButton.render(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
            }

            PlayerBodyAttachment att = mc.player.getData(YsmBodyMod.PLAYER_BODY);
            if (!att.hasBody()) {
                int left = invScreen.getGuiLeft();
                int top = invScreen.getGuiTop();

                for (Slot slot : invScreen.getMenu().slots) {
                    if (slot.container == mc.player.getInventory()) {
                        int slotIdx = slot.getContainerSlot();
                        if (slotIdx >= 9) {
                            int sx = left + slot.x;
                            int sy = top + slot.y;
                            graphics.fill(sx, sy, sx + 16, sy + 16, 0xCC3A1010);
                            graphics.drawCenteredString(mc.font, "§c×", sx + 8, sy + 4, 0xFF5555);
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseClick(ScreenEvent.MouseButtonPressed.Pre event) {
        Screen screen = event.getScreen();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (isAnyYsmScreen(screen) && event.getButton() == 0) {
            double mx = event.getMouseX();
            double my = event.getMouseY();

            if (ysmFreezePoseButton != null && ysmFreezePoseButton.active
                    && mx >= ysmFreezePoseButton.getX() && mx <= ysmFreezePoseButton.getX() + ysmFreezePoseButton.getWidth()
                    && my >= ysmFreezePoseButton.getY() && my <= ysmFreezePoseButton.getY() + ysmFreezePoseButton.getHeight()) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                triggerFreezeArmorStandFrame();
                event.setCanceled(true);
                return;
            }

            if (ysmShopActionButton != null && ysmShopActionButton.active
                    && mx >= ysmShopActionButton.getX() && mx <= ysmShopActionButton.getX() + ysmShopActionButton.getWidth()
                    && my >= ysmShopActionButton.getY() && my <= ysmShopActionButton.getY() + ysmShopActionButton.getHeight()) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                triggerPurchaseAction();
                event.setCanceled(true);
                return;
            }

            Optional<GuiEventListener> clickedChild = screen.getChildAt(mx, my);
            if (clickedChild.isPresent()) {
                YsmBridge.SelectedModelInfo info = YsmBridge.extractFromModelCardWidget(clickedChild.get());
                if (info != null) {
                    selectedModelId = info.modelId();
                    selectedTextureId = info.textureId();
                    selectedDisplayName = info.displayName();
                    updateYsmOverlayButton();
                }
            }
        } else if (screen instanceof AbstractContainerScreen<?> containerScreen) {
            PlayerBodyAttachment att = mc.player.getData(YsmBodyMod.PLAYER_BODY);
            if (!att.hasBody()) {
                Slot hovered = containerScreen.getSlotUnderMouse();
                if (hovered != null && hovered.container == mc.player.getInventory() && hovered.getContainerSlot() >= 9) {
                    event.setCanceled(true);
                }
            }
        }
    }
}
