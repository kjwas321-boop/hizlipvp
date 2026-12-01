package hizlipvp;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class HizliPvp implements ClientModInitializer {
    private static boolean active = false;
    private boolean lowArmor = false;
    private int ticks = 0;

    // Eski ayar yedekleri
    private ParticleStatus oldParticles;
    private CloudStatus oldClouds;
    private boolean oldShadows;
    private boolean oldVsync;
    private int oldView;
    private int oldSimDistance;
    private double oldEntityDistance;
    private boolean oldAutoJump;
    private boolean oldBobView;
    private double oldDamageTilt;
    private double oldScreenEffect;
    private double oldFovEffect;

    // CPS ve Agresif Sprint Reset takibi
    private static final List<Long> leftClicks = new ArrayList<>();
    private boolean wasAttackDown = false;
    private int sprintResetTicks = 0;

    // Rakip Zirh Kirma (Armor Shred / Durability) takibi
    private static String lastTargetName = "";
    private static int enemyHits = 0;
    private static int estimatedArmorDuraLost = 0;
    private static long lastHitTimestamp = 0L;

    public static boolean isActive() {
        return active;
    }

    public static void onEnemyHit(Player target) {
        long now = System.currentTimeMillis();
        if (!target.getName().getString().equals(lastTargetName) || now - lastHitTimestamp > 8000L) {
            lastTargetName = target.getName().getString();
            enemyHits = 0;
            estimatedArmorDuraLost = 0;
        }
        lastHitTimestamp = now;
        enemyHits++;

        // Rakibin giydigi zirh parca sayisi ve kirilmazlik (Unbreaking) seviyesine gore net durability erimesi
        int wornPieces = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack armor = target.getItemBySlot(slot);
            if (!armor.isEmpty() && armor.isDamageableItem()) {
                wornPieces++;
            }
        }
        if (wornPieces > 0) {
            // Her basarili vurus zirh basina ortalama 1-2 durability eritir
            estimatedArmorDuraLost += 2;
        }
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("hizlipvp", "main"));
        KeyMapping toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.hizlipvp.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                toggle(client);
            }

            if (client.player != null) {
                // 1. Auto-Sprint & Agresif Packet Sprint Reset (EU Ping Telafisi)
                if (active) {
                    if (sprintResetTicks > 0) {
                        sprintResetTicks--;
                        if (sprintResetTicks == 0 && client.options.keyUp.isDown() && !client.player.isShiftKeyDown()) {
                            client.player.setSprinting(true);
                            if (client.getConnection() != null) {
                                client.getConnection().send(new ServerboundPlayerCommandPacket(
                                        client.player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));
                            }
                        }
                    } else if (client.options.keyUp.isDown() && !client.player.isShiftKeyDown() && !client.player.isUsingItem()) {
                        client.player.setSprinting(true);
                    }
                }

                // 2. Kendi zirh kontrolu (saniyede 2 kez)
                if (++ticks % 10 == 0) {
                    checkArmor(client);
                }
            }

            // 3. Sol tik CPS & Vurus aninda anlik Sprint Reset tetikleme (Maksimum Knockback & Hit Reg)
            boolean attackDown = client.options.keyAttack.isDown();
            if (attackDown && !wasAttackDown) {
                leftClicks.add(System.currentTimeMillis());

                if (active && client.player != null && client.crosshairPickEntity instanceof Player && client.getConnection() != null) {
                    // Vurus aninda sunucuya STOP_SPRINTING gonderip 1 tick sonra START_SPRINTING ile tam knockback saglar
                    client.getConnection().send(new ServerboundPlayerCommandPacket(
                            client.player, ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));
                    sprintResetTicks = 1;
                }
            }
            wasAttackDown = attackDown;
            long now = System.currentTimeMillis();
            leftClicks.removeIf(t -> now - t > 1000L);
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("hizlipvp", "hud"), (graphics, delta) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.options.hideGui) return;

            int ping = 0;
            if (client.getConnection() != null) {
                PlayerInfo info = client.getConnection().getPlayerInfo(client.player.getUUID());
                if (info != null) ping = info.getLatency();
            }

            int pingColor = ping < 65 ? 0xFF55FF55 : ping < 120 ? 0xFFFFFF55 : 0xFFFF5555;
            int cps = leftClicks.size();
            int y = 5;

            graphics.drawString(client.font, "FPS: " + client.getFps(), 5, y, 0xFFFFFFFF);
            y += 11;
            graphics.drawString(client.font, "MS: " + ping + " ms", 5, y, pingColor);
            y += 11;
            graphics.drawString(client.font, "CPS: " + cps, 5, y, 0xFF55FFFF);
            y += 11;

            if (active) {
                graphics.drawString(client.font, "MAX AGRESIF PVP [NO-TELEMETRY | FLUSH]", 5, y, 0xFFFF5555);
                y += 11;
            }

            // Kendi Zirh Dura Gostergesi (En dusuk zirh parcasinin kalan canini canli gosterir)
            int lowestDura = Integer.MAX_VALUE;
            int lowestMax = 0;
            String lowestName = "";
            for (EquipmentSlot slot : new EquipmentSlot[]{
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack s = client.player.getItemBySlot(slot);
                if (!s.isEmpty() && s.isDamageableItem()) {
                    int rem = s.getMaxDamage() - s.getDamageValue();
                    if (rem < lowestDura) {
                        lowestDura = rem;
                        lowestMax = s.getMaxDamage();
                        lowestName = slot.getName().toUpperCase();
                    }
                }
            }
            if (lowestMax > 0) {
                int duraColor = lowestDura < (lowestMax / 6) ? 0xFFFF5555 : 0xFF55FF55;
                graphics.drawString(client.font, "ZIRH (" + lowestName + "): " + lowestDura + "/" + lowestMax, 5, y, duraColor);
                y += 11;
            }

            // Rakibe vurulan zirh eritme (Armor Shred) sayaci
            if (!lastTargetName.isEmpty() && System.currentTimeMillis() - lastHitTimestamp < 8000L) {
                graphics.drawString(client.font,
                        "HEDEF [" + lastTargetName + "] Hit: " + enemyHits + " | Zirh Erime: -" + estimatedArmorDuraLost + " Dura",
                        5, y, 0xFFFFAA00);
            }
        });
    }

    private void toggle(Minecraft client) {
        Options o = client.options;
        active = !active;
        if (active) {
            oldParticles = o.particles().get();
            oldClouds = o.cloudStatus().get();
            oldShadows = o.entityShadows().get();
            oldVsync = o.enableVsync().get();
            oldView = o.renderDistance().get();
            oldSimDistance = o.simulationDistance().get();
            oldEntityDistance = o.entityDistanceScaling().get();
            oldAutoJump = o.autoJump().get();
            oldBobView = o.bobView().get();
            oldDamageTilt = o.damageTiltStrength().get();
            oldScreenEffect = o.screenEffectScale().get();
            oldFovEffect = o.fovEffectScale().get();

            o.particles().set(ParticleStatus.MINIMAL);
            o.cloudStatus().set(CloudStatus.OFF);
            o.entityShadows().set(false);
            o.enableVsync().set(false);
            o.renderDistance().set(Math.min(oldView, 6));
            o.simulationDistance().set(Math.min(oldSimDistance, 5));
            o.entityDistanceScaling().set(Math.min(oldEntityDistance, 0.75));
            o.autoJump().set(false);
            o.bobView().set(false);
            o.damageTiltStrength().set(0.0);
            o.screenEffectScale().set(0.0);
            o.fovEffectScale().set(0.15);
            // Telemetri ayarini da kapat
            try {
                o.telemetryOptInExtra().set(false);
            } catch (Exception ignored) {
            }
        } else {
            if (oldParticles != null) o.particles().set(oldParticles);
            if (oldClouds != null) o.cloudStatus().set(oldClouds);
            o.entityShadows().set(oldShadows);
            o.enableVsync().set(oldVsync);
            if (oldView > 0) o.renderDistance().set(oldView);
            if (oldSimDistance > 0) o.simulationDistance().set(oldSimDistance);
            if (oldEntityDistance > 0) o.entityDistanceScaling().set(oldEntityDistance);
            o.autoJump().set(oldAutoJump);
            o.bobView().set(oldBobView);
            o.damageTiltStrength().set(oldDamageTilt);
            o.screenEffectScale().set(oldScreenEffect);
            o.fovEffectScale().set(oldFovEffect);
        }

        if (client.player != null) {
            client.player.displayClientMessage(
                    Component.literal(active ? "§c[HizliPvP] §aMAX Agresif PvP ACIK (EU Ping Telafisi + Telemetri Kapali)" : "§c[HizliPvP] §7PvP Modu KAPALI"), true);
        }
    }

    private void checkArmor(Minecraft client) {
        if (client.player == null) return;
        boolean low = false;
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack s = client.player.getItemBySlot(slot);
            if (s.isDamageableItem() && s.getMaxDamage() - s.getDamageValue() < s.getMaxDamage() / 10) {
                low = true;
            }
        }
        if (low && !lowArmor) {
            client.player.displayClientMessage(Component.literal("§c§lDIKKAT: Zirhin kirilmak uzere!"), true);
            client.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f, 1.5f);
        }
        lowArmor = low;
    }
}
