package com.example.ysmbody.client;

import com.example.ysmbody.YsmBodyMod;
import com.example.ysmbody.data.BodyContents;
import com.example.ysmbody.data.PlayerBodyAttachment;
import com.example.ysmbody.logic.YsmBridge;
import com.example.ysmbody.network.OpenArmorStandPosePayload;
import com.example.ysmbody.network.SyncArmorStandPayload;
import com.example.ysmbody.network.SyncBodyStatePayload;
import com.example.ysmbody.network.SyncShopStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

public class ClientPacketHandler {
    public record StandRenderInfo(ItemStack bodyStack, String animName, int frameTick) {}

    public static int clientCurrentPrice = 32;
    public static boolean clientHasFreeQuota = true;
    public static Map<String, String> clientPurchasedOwners = new HashMap<>();
    public static final Map<Integer, StandRenderInfo> armorStandData = new HashMap<>();

    // Active ArmorStand editing context when user sneak+right-clicked an ArmorStand
    public static int editingArmorStandId = -1;
    public static String editingStandModelId = "";
    public static String editingStandTextureId = "-";
    public static float editingStandYaw = 0.0F;
    public static int editingStandStartTick = 0;

    public static void handleSyncBodyState(SyncBodyStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                Entity entity = mc.level.getEntity(payload.entityId());
                if (entity instanceof Player player) {
                    PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
                    att.setEquippedBody(payload.bodyStack());
                    player.refreshDisplayName();
                    if (!payload.bodyStack().isEmpty()) {
                        BodyContents contents = payload.bodyStack().get(YsmBodyMod.BODY_CONTENTS.get());
                        if (contents != null) {
                            YsmBridge.updateClientPlayerYsm(player, contents.modelId(), contents.textureId(), "", 0.0F, false);
                        }
                    }
                }
            }
        });
    }

    public static void handleSyncArmorStand(SyncArmorStandPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (payload.bodyStack().isEmpty()) {
                armorStandData.remove(payload.entityId());
            } else {
                armorStandData.put(payload.entityId(), new StandRenderInfo(payload.bodyStack(), payload.animName(), payload.frameTick()));
            }
        });
    }

    public static void handleOpenArmorStandPose(OpenArmorStandPosePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            editingArmorStandId = payload.entityId();
            editingStandYaw = payload.yaw();
            editingStandStartTick = mc.player.tickCount;

            String modelId = "default";
            String texId = "-";
            StandRenderInfo info = armorStandData.get(payload.entityId());
            if (info != null && !info.bodyStack().isEmpty()) {
                BodyContents contents = info.bodyStack().get(YsmBodyMod.BODY_CONTENTS.get());
                if (contents != null) {
                    if (contents.modelId() != null && !contents.modelId().isBlank()) {
                        modelId = contents.modelId();
                    }
                    if (contents.textureId() != null && !contents.textureId().isBlank()) {
                        texId = contents.textureId();
                    }
                }
            }
            editingStandModelId = modelId;
            editingStandTextureId = texId;

            // Open YSM's native Action Wheel / Extra Animation Screen directly!
            openNativeYsmActionScreen(mc);
        });
    }

    private static void openNativeYsmActionScreen(Minecraft mc) {
        String[] candidates = {
                "com.elfmcys.yesstevemodel.Oo00oOO0OOOo0O0oooO0oOoo",
                "com.elfmcys.yesstevemodel.oo0ooo000oO0ooooooOO0o0o"
        };
        for (String clsName : candidates) {
            try {
                Class<?> cls = Class.forName(clsName);
                try {
                    Screen s = (Screen) cls.getDeclaredConstructor().newInstance();
                    mc.setScreen(s);
                    return;
                } catch (NoSuchMethodException ignored) {
                    Class<?> mainCls = Class.forName("com.elfmcys.yesstevemodel.O0o0Oo0Oo0Ooo0oO000o0OOO");
                    Screen parent = (Screen) mainCls.getDeclaredConstructor().newInstance();
                    Screen s = (Screen) cls.getDeclaredConstructor(mainCls).newInstance(parent);
                    mc.setScreen(s);
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static void handleSyncShopState(SyncShopStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            clientCurrentPrice = payload.currentPrice();
            clientHasFreeQuota = payload.hasFreeQuota();
            clientPurchasedOwners = new HashMap<>(payload.purchasedOwners());
        });
    }
}
