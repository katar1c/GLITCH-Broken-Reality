package dev.glitch;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;

public final class GlitchEffects {
    public static final Holder<MobEffect> CUTSCENE = Registry.registerForHolder(
        BuiltInRegistries.MOB_EFFECT,
        Identifier.fromNamespaceAndPath("glitch", "cutscene"),
        new GlitchMarkerEffect()
    );

    public static final Holder<MobEffect> GLITCH = Registry.registerForHolder(
        BuiltInRegistries.MOB_EFFECT,
        Identifier.fromNamespaceAndPath("glitch", "glitch"),
        new GlitchMarkerEffect()
    );

    private GlitchEffects() {}

    /**
     * Forces the effect class to initialize while Fabric is still in the
     * mod-initialization phase and the built-in registries are writable.
     */
    public static void initialize() {
        // Accessing this class initializes GLITCH before any world ticks.
        GLITCH.value();
    }
}
