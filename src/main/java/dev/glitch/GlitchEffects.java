package dev.glitch;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

public final class GlitchEffects {
    public static final Holder<MobEffect> GLITCH = Registry.registerForHolder(
        BuiltInRegistries.MOB_EFFECT,
        Identifier.fromNamespaceAndPath("glitch", "glitch"),
        new MobEffect(MobEffectCategory.NEUTRAL, 0x39FF78)
    );

    private GlitchEffects() {}
}
