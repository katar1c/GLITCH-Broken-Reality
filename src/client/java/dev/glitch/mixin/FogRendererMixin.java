package dev.glitch.mixin;

import dev.glitch.GlitchEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.renderer.fog.FogRenderer")
public abstract class FogRendererMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void glitch$applyCustomFog(CallbackInfoReturnable<FogData> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.hasEffect(GlitchEffects.GLITCH)) return;
        if (mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE) return;

        FogData fog = cir.getReturnValue();
        float end = Math.min(fog.renderDistanceEnd, 72.0F);
        fog.environmentalStart = Math.min(18.0F, end * 0.25F);
        fog.environmentalEnd = end;
        fog.skyEnd = end;
        fog.cloudEnd = end;
        fog.color.set(0.035F, 0.075F, 0.045F, 1.0F);
    }
}
