package hizlipvp.mixin;

import hizlipvp.HizliPvp;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Shadow
    private int missTime;

    @Shadow
    private int rightClickDelay;

    @Inject(method = "tick", at = @At("HEAD"))
    private void onTick(CallbackInfo ci) {
        if (HizliPvp.isActive()) {
            // Bosa tiklama (miss cooldown) gecikmesini sifirlar: EU pinginde seri vurus tepkisi
            if (this.missTime > 0) {
                this.missTime = 0;
            }
            // Sag tik blok/olta/kristal gecikmesini 1 tick'e dusurerek hizli tepki verir
            if (this.rightClickDelay > 1) {
                this.rightClickDelay = 1;
            }
        }
    }
}
