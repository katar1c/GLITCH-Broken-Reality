package dev.glitch.mixin;

import dev.glitch.GlitchEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class CutsceneHandMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void glitch$hideHandsDuringCutscene(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.hasEffect(GlitchEffects.CUTSCENE)) {
            ci.cancel();
        }
    }
}
