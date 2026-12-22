package dev.glitch.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.glitch.GlitchEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class EchoVisibilityMixin {
    // Minecraft 26.3 changed the renderer API; skip this optional visual hook
    // when the legacy render method is not present instead of crashing startup.
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void glitch$hideEchoesFromUnaffectedPlayers(LivingEntity entity, float yaw, float partialTick,
            PoseStack poseStack, @Coerce Object buffer, int packedLight, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (entity instanceof Mannequin && (mc.player == null || !mc.player.hasEffect(GlitchEffects.GLITCH))) {
            ci.cancel();
        }
    }
}
