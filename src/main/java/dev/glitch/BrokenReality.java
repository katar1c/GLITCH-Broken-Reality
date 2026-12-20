package dev.glitch;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerPlayerEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BrokenReality implements ModInitializer {
    private static final long HOUR_TICKS = 72_000L;
    private static final double CHANCE = 0.055D;
    private static final ResourceKey<Level> BETA = ResourceKey.create(
        Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("glitch", "beta"));
    private static final Set<UUID> BUGGED = ConcurrentHashMap.newKeySet();
    private static long ticks;

    @Override public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(BrokenReality::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { BUGGED.clear(); ticks = 0; });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (BUGGED.contains(newPlayer.getUUID())) refreshBug(newPlayer);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("glitch")
                .then(Commands.literal("trigger").executes(ctx -> {
                    if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return 0;
                    trigger(p); return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("bug").executes(ctx -> {
                    if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return 0;
                    applyBug(p); return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("beta").executes(ctx -> {
                    if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return 0;
                    teleportBeta(p); return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("reset").executes(ctx -> {
                    if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return 0;
                    BUGGED.remove(p.getUUID());
                    p.removeEffect(MobEffects.NAUSEA);
                    p.removeEffect(MobEffects.DARKNESS);
                    p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    p.sendSystemMessage(Component.literal("§a[GLITCH] БАГ сброшен."));
                    return Command.SINGLE_SUCCESS;
                }))
            )
        );
    }

    private static void tick(MinecraftServer server) {
        ticks++;
        if (ticks % 40 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers())
                if (BUGGED.contains(p.getUUID())) refreshBug(p);
        }
        if (ticks < HOUR_TICKS) return;
        ticks = 0;
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (Math.random() < CHANCE) trigger(p);
    }

    private static void trigger(ServerPlayer p) {
        if (Math.random() < 0.5D) teleportBeta(p); else applyBug(p);
    }

    private static void applyBug(ServerPlayer p) {
        BUGGED.add(p.getUUID());
        refreshBug(p);
        p.sendSystemMessage(Component.literal("§d§l[GLITCH] §fТЫ СТАЛ ЧАСТЬЮ ОШИБКИ."));
    }

    private static void refreshBug(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 0, true, false, true));
        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, true, false, true));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 0, true, false, true));
    }

    private static void teleportBeta(ServerPlayer p) {
        ServerLevel beta = p.getServer().getLevel(BETA);
        if (beta == null) {
            p.sendSystemMessage(Component.literal("§c[GLITCH] Измерение glitch:beta не зарегистрировано."));
            return;
        }
        BlockPos pos = BlockPos.containing(p.getX(), 100, p.getZ());
        BlockPos safe = beta.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos);
        p.teleportTo(beta, safe.getX() + 0.5, safe.getY() + 1.0, safe.getZ() + 0.5,
            Set.of(), p.getYRot(), p.getXRot());
        p.sendSystemMessage(Component.literal("§5[GLITCH] §fРЕАЛЬНОСТЬ ПОВРЕЖДЕНА."));
    }
}
