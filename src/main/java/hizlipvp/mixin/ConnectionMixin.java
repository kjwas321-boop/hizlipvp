package hizlipvp.mixin;

import io.netty.channel.Channel;
import io.netty.channel.ChannelConfig;
import io.netty.channel.ChannelOption;
import io.netty.channel.WriteBufferWaterMark;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public class ConnectionMixin {
    @Shadow
    private Channel channel;

    @Inject(method = "channelActive", at = @At("TAIL"))
    private void onChannelActive(CallbackInfo ci) {
        if (this.channel != null) {
            ChannelConfig config = this.channel.config();
            try {
                // Nagle algoritmasini tamamen kapatir: EU sunucularinda paket birikmesini (latency spike) onler
                config.setOption(ChannelOption.TCP_NODELAY, true);
                // Ag onceligini Dusuk Gecikme + Yuksek Guvenilirlik olarak isaretler
                config.setOption(ChannelOption.IP_TOS, 0x10 | 0x08);
                // Cikis tamponunu kucuk tutarak kuyruk gecikmesini (bufferbloat) sifirlar
                config.setOption(ChannelOption.WRITE_BUFFER_WATER_MARK, new WriteBufferWaterMark(1024, 4096));
            } catch (Exception ignored) {
            }
        }
    }

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;Z)V", at = @At("TAIL"))
    private void onSendImmediateFlush(Packet<?> packet, PacketSendListener listener, boolean flush, CallbackInfo ci) {
        // Kritik PvP paketleri (Saldiri, Sprint Reset, Hareket, Swing, Item Kullanimi) beklemeden aninda flush edilir
        if (this.channel != null && this.channel.isActive() && !flush) {
            if (packet instanceof ServerboundInteractPacket
                    || packet instanceof ServerboundPlayerCommandPacket
                    || packet instanceof ServerboundMovePlayerPacket
                    || packet instanceof ServerboundSwingPacket
                    || packet instanceof ServerboundPlayerActionPacket
                    || packet instanceof ServerboundUseItemPacket
                    || packet instanceof ServerboundUseItemOnPacket) {
                this.channel.flush();
            }
        }
    }
}
