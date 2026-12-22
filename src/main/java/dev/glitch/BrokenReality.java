package dev.glitch;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BrokenReality implements ModInitializer {
    private static final long RANDOM_EVENT_INTERVAL_TICKS = 12_000L;
    private static final ResourceKey<Level> BETA = ResourceKey.create(
        Registries.DIMENSION, Identifier.fromNamespaceAndPath("glitch", "beta"));
    private static final java.util.Map<UUID, BetaReturn> BETA_RETURNS = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, Long> NEXT_ECHO_ROLL = new ConcurrentHashMap<>();
    private static final List<Portal> PORTALS = new ArrayList<>();
    private static final List<Echo> ECHOES = new ArrayList<>();
    private static final String PERMANENT_GLITCH_TAG = "symptoms_permanent_glitch";
    private static final DustParticleOptions BLACK = new DustParticleOptions(0x000000, 1.5f);
    private static long ticks;

    private record Portal(ServerLevel level, double x, double y, double z, long expiresAt) {}
    private record EchoPos(double x, double y, double z, float yaw) {}
    private record Echo(Mannequin phantom, ServerPlayer target, Deque<EchoPos> history, long expiresAt, int delayTicks, double offsetX, double offsetZ, double wobblePhase, float yawOffset) {}
    private record BetaReturn(ResourceKey<Level> dimension, double x, double y, double z, float yaw, float pitch, long returnAt) {}

    @Override public void onInitialize() {
        // Register custom effects before Minecraft freezes the built-in registries.
        GlitchEffects.initialize();
        ServerTickEvents.END_SERVER_TICK.register(BrokenReality::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { PORTALS.clear(); ECHOES.clear(); BETA_RETURNS.clear(); NEXT_ECHO_ROLL.clear(); ticks = 0; });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof Mannequin));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (oldPlayer.getTags().contains(PERMANENT_GLITCH_TAG)
                || oldPlayer.hasEffect(GlitchEffects.GLITCH)) {
                applyGlitchEffect(newPlayer);
            }
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("glitch")
                .then(Commands.literal("trigger")
                    .executes(ctx -> { if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return 0; trigger(p); return 1; })
                    .then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                        for (ServerPlayer p : EntityArgument.getPlayers(ctx, "players")) trigger(p);
                        return Command.SINGLE_SUCCESS;
                    })))
                .then(Commands.literal("bug")
                    .executes(ctx -> { if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return 0; applyBug(p); return 1; })
                    .then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                        for (ServerPlayer p : EntityArgument.getPlayers(ctx, "players")) applyBug(p);
                        return Command.SINGLE_SUCCESS;
                    })))
                .then(Commands.literal("beta")
                    .executes(ctx -> { if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return 0; spawnPortal((ServerLevel)p.level(), p); return 1; })
                    .then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                        for (ServerPlayer p : EntityArgument.getPlayers(ctx, "players")) spawnPortal((ServerLevel)p.level(), p);
                        return Command.SINGLE_SUCCESS;
                    })))
                .then(Commands.literal("echo")
                    .executes(ctx -> { if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return 0; spawnEcho(p); return Command.SINGLE_SUCCESS; })
                    .then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                        for (ServerPlayer p : EntityArgument.getPlayers(ctx, "players")) spawnEcho(p);
                        return Command.SINGLE_SUCCESS;
                    })))
                .then(Commands.literal("reset")
                    .executes(ctx -> { if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return 0; resetBug(p); return 1; })
                    .then(Commands.argument("players", EntityArgument.players()).executes(ctx -> {
                        for (ServerPlayer p : EntityArgument.getPlayers(ctx, "players")) resetBug(p);
                        return Command.SINGLE_SUCCESS;
                    })))
            )
        );
    }

    private static void tick(MinecraftServer server) {
        ticks++;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            // Re-apply the marker if milk or another cleanse removed the active instance.
            // The entity tag is saved with player data, so it survives death and relogging.
            if (p.getTags().contains(PERMANENT_GLITCH_TAG) && !p.hasEffect(GlitchEffects.GLITCH)) {
                p.addEffect(new MobEffectInstance(GlitchEffects.GLITCH, -1, 0, false, false, false));
            }
            if (p.hasEffect(GlitchEffects.GLITCH)) {
                long next = NEXT_ECHO_ROLL.computeIfAbsent(p.getUUID(), id -> ticks + 360L);
                if (ticks >= next) {
                    NEXT_ECHO_ROLL.put(p.getUUID(), ticks + 360L);
                    if (Math.random() < 0.45D) spawnEcho(p);
                }
            } else {
                NEXT_ECHO_ROLL.remove(p.getUUID());
            }
            BetaReturn back = BETA_RETURNS.get(p.getUUID());
            if (back != null && ticks >= back.returnAt()) {
                ServerLevel destination = server.getLevel(back.dimension());
                if (destination != null) {
                    p.teleportTo(destination, back.x(), back.y(), back.z(), Set.of(), back.yaw(), back.pitch(), false);
                }
                BETA_RETURNS.remove(p.getUUID());
            }
        }
        for (int i = PORTALS.size() - 1; i >= 0; i--) {
            Portal portal = PORTALS.get(i);
            if (server.overworld().getGameTime() > portal.expiresAt()) { PORTALS.remove(i); continue; }
            drawPortal(portal);
            for (ServerPlayer player : portal.level().players()) {
                if (player.distanceToSqr(portal.x(), portal.y(), portal.z()) < 2.8 * 2.8) {
                    teleportBeta(player);
                    PORTALS.remove(i);
                    break;
                }
            }
        }

        for (int i = ECHOES.size() - 1; i >= 0; i--) {
            Echo echo = ECHOES.get(i);
            if (ticks >= echo.expiresAt() || !echo.target().isAlive()) {
                echo.phantom().discard();
                ECHOES.remove(i);
                continue;
            }
            Deque<EchoPos> history = echo.history();
            history.addLast(new EchoPos(echo.target().getX(), echo.target().getY(),
                echo.target().getZ(), echo.target().getYRot()));
            if (history.size() > echo.delayTicks()) {
                EchoPos delayed = history.removeFirst();
                double phase = ticks * 0.075D + echo.wobblePhase();
                double wobbleX = Math.sin(phase) * 0.18D;
                double wobbleZ = Math.cos(phase * 0.83D) * 0.18D;
                echo.phantom().setPos(delayed.x() + echo.offsetX() + wobbleX, delayed.y(),
                    delayed.z() + echo.offsetZ() + wobbleZ);
                echo.phantom().setYRot(delayed.yaw() + echo.yawOffset());
                echo.phantom().setYHeadRot(delayed.yaw() + echo.yawOffset());
            }
            if (ticks % 3 == 0) {
                double px = echo.phantom().getX(), py = echo.phantom().getY() + 1.0, pz = echo.phantom().getZ();
                ServerLevel echoLevel = (ServerLevel)echo.phantom().level();
                echoLevel.sendParticles(ParticleTypes.PORTAL, px, py, pz, 5, 0.35, 0.65, 0.35, 0.02);
                echoLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, px, py, pz, 2, 0.2, 0.4, 0.2, 0.01);
                echoLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 3, 0.3, 0.7, 0.3, 0.01);
            }
        }

        if (ticks % RANDOM_EVENT_INTERVAL_TICKS == 0) {
            List<ServerPlayer> online = server.getPlayerList().getPlayers();
            if (!online.isEmpty()) {
                ServerPlayer chosen = online.get((int)(Math.random() * online.size()));
                trigger(chosen);
            }
        }
    }

    private static void trigger(ServerPlayer p) {
        double event = Math.random();
        if (event < 1.0D / 3.0D) spawnPortal((ServerLevel)p.level(), p);
        else if (event < 2.0D / 3.0D) applyBug(p);
        else spawnEcho(p);
    }

    private static void spawnEcho(ServerPlayer target) {
        ServerLevel level = (ServerLevel)target.level();
        int copies = 3 + (int)(Math.random() * 3);
        for (int i = 0; i < copies; i++) {
            // Scatter echoes independently instead of arranging them in a ring.
            double angle = Math.random() * Math.PI * 2.0;
            double distance = 1.25D + Math.random() * 4.0D;
            double x = target.getX() + Math.cos(angle) * distance;
            double z = target.getZ() + Math.sin(angle) * distance;
            int delayTicks = 22 + (int)(Math.random() * 43.0D);
            double offsetX = (Math.random() - 0.5D) * 0.9D;
            double offsetZ = (Math.random() - 0.5D) * 0.9D;
            double wobblePhase = Math.random() * Math.PI * 2.0D;
            float yawOffset = (float)((Math.random() - 0.5D) * 28.0D);
            Mannequin phantom = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
            if (phantom == null) continue;
            phantom.setPos(x, target.getY(), z);
            phantom.setComponent(DataComponents.PROFILE, ResolvableProfile.createUnresolved(target.getUUID()));
            phantom.setSilent(true);
            phantom.setGlowingTag(false);
            phantom.setYRot(target.getYRot());
            phantom.setYHeadRot(target.getYRot());
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack item = target.getItemBySlot(slot);
                if (!item.isEmpty()) phantom.setItemSlot(slot, item.copy());
            }
            level.addFreshEntity(phantom);
            ECHOES.add(new Echo(phantom, target, new ArrayDeque<>(), ticks + 20L * 12L, delayTicks, offsetX, offsetZ, wobblePhase, yawOffset));
        }
    }

    private static void applyBug(ServerPlayer p) {
        applyGlitchEffect(p);
    }

    private static void resetBug(ServerPlayer p) {
        p.removeTag(PERMANENT_GLITCH_TAG);
        p.removeEffect(GlitchEffects.GLITCH);
        p.sendSystemMessage(Component.literal("§a[GLITCH] БАГ сброшен."));
    }

    private static void applyGlitchEffect(ServerPlayer p) {
        // Persist the infection on the player entity so milk cannot cleanse it permanently
        // and the tag is restored with the player after death or relogging.
        p.addTag(PERMANENT_GLITCH_TAG);
        p.addEffect(new MobEffectInstance(GlitchEffects.GLITCH, -1, 0, false, false, false));
    }

    private static void spawnPortal(ServerLevel level, ServerPlayer anchor) {
        ServerLevel beta = level.getServer().getLevel(BETA);
        if (beta == null) {
            anchor.sendSystemMessage(Component.literal("§c[GLITCH] Измерение glitch:beta не зарегистрировано."));
            return;
        }
        double angle = Math.random() * Math.PI * 2.0;
        double distance = 12.0 + Math.random() * 88.0;
        int x = (int)Math.floor(anchor.getX() + Math.cos(angle) * distance);
        int z = (int)Math.floor(anchor.getZ() + Math.sin(angle) * distance);
        BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
        if (!level.getBlockState(surface.below()).isSolid()) {
            anchor.sendSystemMessage(Component.literal("§c[GLITCH] Не удалось найти поверхность для портала."));
            return;
        }
        Portal portal = new Portal(level, surface.getX() + 0.5, surface.getY() + 1.0, surface.getZ() + 0.5,
            level.getGameTime() + 20L * 90L);
        PORTALS.add(portal);
    }

    private static void drawPortal(Portal portal) {
        ServerLevel level = portal.level();
        double x = portal.x(), y = portal.y() + 1.0, z = portal.z();
        for (int i = 0; i < 18; i++) {
            double a = i * Math.PI * 2.0 / 18.0;
            double jitter = (Math.random() - 0.5) * 0.12;
            double px = x + Math.cos(a) * (0.8 + jitter);
            double py = y + (i / 18.0) * 2.1;
            double pz = z + Math.sin(a) * (0.18 + jitter);
            level.sendParticles(BLACK, px, py, pz, 2, 0.025, 0.04, 0.025, 0.0);
            if (i % 3 == 0) level.sendParticles(ParticleTypes.PORTAL, px, py, pz, 1, 0.04, 0.05, 0.04, 0.02);
        }
        for (int i = 0; i < 5; i++) {
            double px = x + (Math.random() - 0.5) * 1.7;
            double py = y + Math.random() * 2.0;
            double pz = z + (Math.random() - 0.5) * 0.25;
            level.sendParticles(BLACK, px, py, pz, 1, 0, 0, 0, 0);
        }
    }

    private static void teleportBeta(ServerPlayer p) {
        ServerLevel beta = p.level().getServer().getLevel(BETA);
        if (beta == null) return;
        BETA_RETURNS.put(p.getUUID(), new BetaReturn(p.level().dimension(), p.getX(), p.getY(), p.getZ(),
            p.getYRot(), p.getXRot(), ticks + 20L * 60L));
        int x = (int)Math.floor(p.getX()), z = (int)Math.floor(p.getZ());
        BlockPos safe = findSafeSurface(beta, x, z);
        p.teleportTo(beta, safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5,
            Set.of(), p.getYRot(), p.getXRot(), false);
    }

    private static BlockPos findSafeSurface(ServerLevel level, int originX, int originZ) {
        for (int radius = 0; radius <= 64; radius += 4) {
            for (int dx = -radius; dx <= radius; dx += Math.max(1, radius / 4)) {
                for (int dz = -radius; dz <= radius; dz += Math.max(1, radius / 4)) {
                    int x = originX + dx, z = originZ + dz;
                    BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
                    if (level.getBlockState(top).isAir() && level.getBlockState(top.above()).isAir()
                        && level.getBlockState(top.below()).isSolid()) return top;
                }
            }
        }
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(originX, 0, originZ)).above();
    }
}
