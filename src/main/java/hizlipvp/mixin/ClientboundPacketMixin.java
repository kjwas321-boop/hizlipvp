package hizlipvp.mixin;

import hizlipvp.HizliPvp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientboundPacketMixin {
    // Rakibe vurus isabet ettiginde sunucudan gelen hasar paketini yakalayip rakibin zirh durability kaybini hesaplar
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void onDamageEvent(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (packet.sourceEntityId() == mc.player.getId()) {
            Entity target = mc.level.getEntity(packet.entityId());
            if (target instanceof Player targetPlayer) {
                HizliPvp.onEnemyHit(targetPlayer);
            }
        }
    }

    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void onEntityEvent(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        // EntityEvent 2 = Hurt animasyonu (bazi sunucular DamageEvent yerine bunu gonderir)
        if (packet.getEventId() == 2) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
            Entity target = packet.getEntity(mc.level);
            if (target instanceof Player targetPlayer && targetPlayer != mc.player) {
                if (mc.player.distanceToSqr(targetPlayer) <= 36.0) {
                    HizliPvp.onEnemyHit(targetPlayer);
                }
            }
        }
    }
}
