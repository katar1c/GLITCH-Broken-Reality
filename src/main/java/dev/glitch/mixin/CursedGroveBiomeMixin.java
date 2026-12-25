package dev.glitch.mixin;

import com.mojang.datafixers.util.Pair;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.OverworldBiomeBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OverworldBiomeBuilder.class)
public abstract class CursedGroveBiomeMixin {
    private static final ResourceKey<Biome> GLITCH$CURSED_GROVE = ResourceKey.create(
        Registries.BIOME,
        Identifier.fromNamespaceAndPath("glitch", "cursed_grove")
    );

    @Inject(method = "addBiomes", at = @At("TAIL"))
    private void glitch$addCursedGrove(
        Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> biomes,
        CallbackInfo ci
    ) {
        Climate.ParameterPoint climate = Climate.parameters(
            Climate.Parameter.span(-0.15F, 0.15F),
            Climate.Parameter.span(-0.20F, 0.35F),
            Climate.Parameter.span(0.30F, 0.70F),
            Climate.Parameter.span(-0.20F, 0.20F),
            Climate.Parameter.point(0.0F),
            Climate.Parameter.span(-0.15F, 0.15F),
            0.0F
        );
        biomes.accept(Pair.of(climate, GLITCH$CURSED_GROVE));
    }
}
