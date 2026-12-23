package dev.glitch.mixin;

import dev.glitch.GlitchEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    private static final ResourceKey<Level> BETA = ResourceKey.create(
        Registries.DIMENSION, Identifier.fromNamespaceAndPath("glitch", "beta"));
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void glitch$applyCustomFog(CallbackInfoReturnable<FogData> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        FogData fog = cir.getReturnValue();
        if (mc.level.dimension().equals(BETA)) {
            // Dense neutral-grey fog is native to Beta and does not depend on a potion effect.
            fog.environmentalStart = 0.0F;
            fog.environmentalEnd = 34.0F;
            fog.skyEnd = 34.0F;
            fog.cloudEnd = 34.0F;
            fog.color.set(0.31F, 0.32F, 0.33F, 1.0F);
            return;
        }
        if (!mc.player.hasEffect(GlitchEffects.GLITCH)) return;
        float end = Math.min(fog.renderDistanceEnd, 72.0F);
        fog.environmentalStart = Math.min(18.0F, end * 0.25F);
        fog.environmentalEnd = end;
        fog.skyEnd = end;
        fog.cloudEnd = end;
        fog.color.set(0.035F, 0.075F, 0.045F, 1.0F);
    }
}
