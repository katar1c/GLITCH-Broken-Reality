package dev.glitch;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityType;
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
    private static final java.util.Map<UUID, Long> ANOMALY_COOLDOWNS = new ConcurrentHashMap<>();
    private static final Identifier GLITCH_BLOCK_ID = Identifier.fromNamespaceAndPath("glitch", "glitch_block");
    public static final Block GLITCH_BLOCK = Registry.register(BuiltInRegistries.BLOCK,
        GLITCH_BLOCK_ID,
        new Block(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK, GLITCH_BLOCK_ID))
            .strength(-1.0F, 3600000.0F)
            .noLootTable()));
    private static final Identifier ERROR_BLOCK_ID = Identifier.fromNamespaceAndPath("glitch", "error_block");
    private static final VoxelShape ERROR_BLOCK_SHAPE = Shapes.or(
        Shapes.box(0.0D, 0.0D, 0.0D, 1.0D, 0.625D, 1.0D),
        Shapes.box(0.375D, 0.625D, 0.375D, 0.625D, 1.0D, 0.625D));
    public static final Block ERROR_BLOCK = Registry.register(BuiltInRegistries.BLOCK,
        ERROR_BLOCK_ID,
        new Block(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK, ERROR_BLOCK_ID))
            .strength(-1.0F, 3600000.0F)
            .noLootTable()
            .noOcclusion()) {
            @Override
            public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
                return ERROR_BLOCK_SHAPE;
            }
        });
    private static final ResourceKey<Level> BETA = ResourceKey.create(
        Registries.DIMENSION, Identifier.fromNamespaceAndPath("glitch", "beta"));
    private static final java.util.Map<UUID, BetaReturn> BETA_RETURNS = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, Long> NEXT_ECHO_ROLL = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, Long> BETA_ANOMALY_NEXT = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, BetaMemory> BETA_MEMORY = new ConcurrentHashMap<>();
    private record MemoryBlock(int x, int y, int z, BlockState state) {}
    private static final class BetaMemory {
        final Set<Long> visitedChunks = ConcurrentHashMap.newKeySet();
        final java.util.List<MemoryBlock> nearbyBlocks = new java.util.concurrent.CopyOnWriteArrayList<>();
        final Set<Long> echoedChunks = ConcurrentHashMap.newKeySet();
        double traveled;
        double fear;
        double curiosity;
        int revisitCount;
        double lastX, lastZ;
        long enteredAt;
        long lastSample;
        long lastChunkKey;
        boolean hasLastChunk;
        boolean initialized;
    }
    private static final List<Portal> PORTALS = new ArrayList<>();
    private static final List<Echo> ECHOES = new ArrayList<>();
    private static final List<Observer> OBSERVERS = new ArrayList<>();
    private static final List<ParadoxHunt> PARADOXES = new ArrayList<>();
    private record ParadoxForm(String name, EntityType<?> type) {}
    // 50 silhouettes: humanoid/monstrous, animal-like, and inanimate.
    private static final List<ParadoxForm> PARADOX_FORMS = List.of(
        new ParadoxForm("Пустой человек", EntityTypes.MANNEQUIN),
        new ParadoxForm("Разорванный", EntityTypes.ZOMBIE),
        new ParadoxForm("Пепельный", EntityTypes.HUSK),
        new ParadoxForm("Утопленник без лица", EntityTypes.DROWNED),
        new ParadoxForm("Костяной наблюдатель", EntityTypes.SKELETON),
        new ParadoxForm("Мёрзлый силуэт", EntityTypes.STRAY),
        new ParadoxForm("Чёрный каркас", EntityTypes.WITHER_SKELETON),
        new ParadoxForm("Взрывная оболочка", EntityTypes.CREEPER),
        new ParadoxForm("Длиннорукий", EntityTypes.ENDERMAN),
        new ParadoxForm("Ведьма из помех", EntityTypes.WITCH),
        new ParadoxForm("Кривой страж", EntityTypes.VINDICATOR),
        new ParadoxForm("Охотник", EntityTypes.PILLAGER),
        new ParadoxForm("Летающий обломок", EntityTypes.VEX),
        new ParadoxForm("Тень с крыльями", EntityTypes.PHANTOM),
        new ParadoxForm("Горящий контур", EntityTypes.BLAZE),
        new ParadoxForm("Паук на двух ногах", EntityTypes.SPIDER),
        new ParadoxForm("Подземный скребок", EntityTypes.CAVE_SPIDER),
        new ParadoxForm("Живой пиксель", EntityTypes.SILVERFISH),
        new ParadoxForm("Ошибка эндер-мира", EntityTypes.ENDERMITE),
        new ParadoxForm("Сгусток", EntityTypes.SLIME),
        new ParadoxForm("Волк с пустыми глазами", EntityTypes.WOLF),
        new ParadoxForm("Кошка-двойник", EntityTypes.CAT),
        new ParadoxForm("Лиса без тени", EntityTypes.FOX),
        new ParadoxForm("Кролик с лишними движениями", EntityTypes.RABBIT),
        new ParadoxForm("Летучая мышь", EntityTypes.BAT),
        new ParadoxForm("Пчелиный рой", EntityTypes.BEE),
        new ParadoxForm("Сломанный аллай", EntityTypes.ALLAY),
        new ParadoxForm("Свинья с человеческой походкой", EntityTypes.PIG),
        new ParadoxForm("Корова-перевёртыш", EntityTypes.COW),
        new ParadoxForm("Овца из шума", EntityTypes.SHEEP),
        new ParadoxForm("Курица без головы", EntityTypes.CHICKEN),
        new ParadoxForm("Лошадь-пустышка", EntityTypes.HORSE),
        new ParadoxForm("Осёл с чужой тенью", EntityTypes.DONKEY),
        new ParadoxForm("Козёл с длинными ногами", EntityTypes.GOAT),
        new ParadoxForm("Лягушка из разлома", EntityTypes.FROG),
        new ParadoxForm("Черепаха-обломок", EntityTypes.TURTLE),
        new ParadoxForm("Панда с пустой пастью", EntityTypes.PANDA),
        new ParadoxForm("Белый медведь", EntityTypes.POLAR_BEAR),
        new ParadoxForm("Лама с двумя головами", EntityTypes.LLAMA),
        new ParadoxForm("Верблюд без горбов", EntityTypes.CAMEL),
        new ParadoxForm("Бронированное животное", EntityTypes.ARMADILLO),
        new ParadoxForm("Сниффер из прошлого", EntityTypes.SNIFFER),
        new ParadoxForm("Морской силуэт", EntityTypes.SQUID),
        new ParadoxForm("Дельфин-эхо", EntityTypes.DOLPHIN),
        new ParadoxForm("Плывущий сундук", EntityTypes.CHEST_MINECART),
        new ParadoxForm("Пустая вагонетка", EntityTypes.MINECART),
        new ParadoxForm("Ходячий динамит", EntityTypes.TNT),
        new ParadoxForm("Манекен без владельца", EntityTypes.ARMOR_STAND),
        new ParadoxForm("Ложное ядро", EntityTypes.END_CRYSTAL),
        new ParadoxForm("Падающий блок", EntityTypes.FALLING_BLOCK)
    );
    private static long nextParadoxSpawnAt = 20L * 60L;
    private static long nextBetaParadoxSpawnAt = 20L * 60L * 3L;
    private static final Set<UUID> PERMANENT_GLITCH_PLAYERS = ConcurrentHashMap.newKeySet();
    private static final DustParticleOptions BLACK = new DustParticleOptions(0x000000, 1.5f);
    private static long ticks;
    private static boolean betaEventStarted;
    private static boolean mergeEndingStarted;
    private static ServerLevel mergeLevel;
    private static double mergeX, mergeY, mergeZ;
    private static long mergeStartedAt = -1L;
    private static long mergeLastRiftAt = -1L;

    private record Portal(ServerLevel level, double x, double y, double z, long expiresAt) {}
    private record EchoPos(double x, double y, double z, float yaw) {}
    private record Observer(Mannequin phantom, ServerPlayer target, long expiresAt) {}
    private static final class ParadoxHunt {
        final Entity entity;
        final UUID targetId;
        final long expiresAt;
        final int form;
        int kills;
        long nextAttackAt;
        long lastAttackAt;
        double speed = 0.012D;
        double driftPhase = Math.random() * Math.PI * 2.0D;
        ParadoxHunt(Entity entity, UUID targetId, long expiresAt, int form) {
            this.entity = entity; this.targetId = targetId; this.expiresAt = expiresAt; this.form = form;
        }
    }
    private record Echo(Mannequin phantom, ServerPlayer target, Deque<EchoPos> history, long expiresAt, int delayTicks, double offsetX, double offsetZ, double wobblePhase, float yawOffset) {}
    private record BetaReturn(ResourceKey<Level> dimension, double x, double y, double z, float yaw, float pitch, long returnAt) {}
    private static final class Repetition {
        final ServerPlayer player;
        long nextAt;
        int remaining;
        Repetition(ServerPlayer player, long nextAt, int remaining) { this.player = player; this.nextAt = nextAt; this.remaining = remaining; }
    }
    private static final List<Repetition> REPETITIONS = new ArrayList<>();
    private static final List<Cutscene> CUTSCENES = new ArrayList<>();
    private static final List<EntryScene> ENTRY_SCENES = new ArrayList<>();
    private static final Set<UUID> PENDING_ENTRY_SCENES = ConcurrentHashMap.newKeySet();
    private static final DustParticleOptions WHITE = new DustParticleOptions(0xFFFFFF, 1.25f);
    private record EntryScene(ServerPlayer player, ServerLevel level, Entity camera,
                              double targetX, double targetY, double targetZ,
                              double startX, double startY, double startZ, double cameraX, double cameraY, double cameraZ,
                              float yaw, float pitch, int variant, long startedAt) {}
    private record Cutscene(ServerPlayer player, ServerLevel originLevel, double originX, double originY, double originZ, float originYaw, float originPitch, ServerLevel level, BlockPos center, Mannequin standIn, long startedAt, long endsAt) {}


    @Override public void onInitialize() {
        CursedGroveWood.initialize();
        // Register custom effects before Minecraft freezes the built-in registries.
        GlitchEffects.initialize();
        GlitchSounds.initialize();
        ServerTickEvents.END_SERVER_TICK.register(BrokenReality::tick);
        // Play the arrival sequence on reconnect, not when /cutscene ends.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            // JOIN fires during the connection's spawn/configuration sequence. Defer all
            // camera/chunk-tracking changes until the next server tick, after placement.
            if (GlitchStory.isEntrySceneUnlocked()) {
                PENDING_ENTRY_SCENES.add(handler.player.getUUID());
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register(BrokenReality::restorePermanentBetaRift);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { PORTALS.clear(); ECHOES.clear(); OBSERVERS.clear(); REPETITIONS.clear(); CUTSCENES.clear(); ENTRY_SCENES.clear(); PENDING_ENTRY_SCENES.clear(); PARADOXES.forEach(h -> h.entity.discard()); PARADOXES.clear(); BETA_RETURNS.clear(); NEXT_ECHO_ROLL.clear(); BETA_ANOMALY_NEXT.clear(); BETA_MEMORY.clear(); ANOMALY_COOLDOWNS.clear(); PERMANENT_GLITCH_PLAYERS.clear(); betaEventStarted = false; mergeEndingStarted = false; ticks = 0; });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof Mannequin)
            && PARADOXES.stream().noneMatch(hunt -> hunt.entity.getUUID().equals(entity.getUUID())));
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
            PARADOXES.stream().noneMatch(hunt -> hunt.entity.getUUID().equals(entity.getUUID())));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (PERMANENT_GLITCH_PLAYERS.contains(oldPlayer.getUUID())
                || oldPlayer.hasEffect(GlitchEffects.GLITCH)) {
                applyGlitchEffect(newPlayer);
            }
            if (oldPlayer.level().dimension().equals(BETA)) {
                ServerLevel overworld = ((ServerLevel) newPlayer.level()).getServer().overworld();
                BlockPos spawn = overworld.getRespawnData().pos();
                newPlayer.teleportTo(overworld, spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D,
                    Set.of(), overworld.getRespawnData().yaw(), 0.0F, false);
                BETA_RETURNS.remove(oldPlayer.getUUID());
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof ServerPlayer player) {
                recordParadoxKill(player);
            }
            if (entity instanceof ServerPlayer player && player.level().dimension().equals(BETA)) {
                Component message = Component.literal("* Игрок " + player.getScoreboardName()
                    + " умер по ").append(Component.literal("ERROR_404_GLITCH")
                    .withStyle(style -> style.withObfuscated(true))).append(Component.literal(" *"));
                ((ServerLevel) player.level()).getServer().getPlayerList().broadcastSystemMessage(message, false);
                BETA_RETURNS.remove(player.getUUID());
            }
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("cutscene")
                .executes(ctx -> {
                    if (!(ctx.getSource().getEntity() instanceof ServerPlayer player)) return 0;
                    startCutscene(player);
                    return Command.SINGLE_SUCCESS;
                })
            );
            dispatcher.register(Commands.literal("glitchadmin")
                .then(Commands.literal("merge")
                    .requires(source -> source.getEntity() instanceof ServerPlayer player
                        && source.getServer().getPlayerList().isOp(player.nameAndId()))
                    .executes(ctx -> startMergeFromPlayer(ctx.getSource())))
                .then(Commands.literal("paradox")
                    .requires(BrokenReality::isServerConsole)
                    .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> consoleSpawnParadox(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("portal")
                    .requires(BrokenReality::isServerConsole)
                    .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> consoleSpawnPortal(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("anomaly")
                    .requires(BrokenReality::isServerConsole)
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("type", com.mojang.brigadier.arguments.StringArgumentType.word())
                            .executes(ctx -> consoleSpawnAnomaly(ctx.getSource(),
                                EntityArgument.getPlayer(ctx, "player"),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "type"))))))
                .then(Commands.literal("say")
                    .requires(BrokenReality::isServerConsole)
                    .then(Commands.argument("sender", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .then(Commands.argument("message", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                            .executes(ctx -> consoleHudMessage(ctx.getSource(),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "sender"),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "message"))))))
                .then(Commands.literal("msg")
                    .requires(BrokenReality::isServerConsole)
                    .then(Commands.argument("sender", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .then(Commands.argument("player", EntityArgument.player())
                            .then(Commands.argument("message", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(ctx -> consoleHudPrivateMessage(ctx.getSource(),
                                    com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "sender"),
                                    EntityArgument.getPlayer(ctx, "player"),
                                    com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "message")))))))
            );
        });
    }

    private static int startMergeFromPlayer(net.minecraft.commands.CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
            source.sendFailure(Component.literal("Эту команду нужно выполнить из чата игрока."));
            return 0;
        }
        if (mergeEndingStarted) {
            source.sendFailure(Component.literal("[SYMPTOMS] Концовка «Слияние» уже запущена."));
            return 0;
        }
        ServerLevel level = (ServerLevel) player.level();
        double x = player.getX(), y = player.getY(), z = player.getZ();
        // Reuse an existing permanent rift nearby; the ordinary Beta portal
        // activation must not prevent the separate Fusion ending from starting.
        final double searchX = x;
        final double searchZ = z;
        Portal rift = PORTALS.stream()
            .filter(portal -> portal.level() == level && portal.expiresAt() == Long.MAX_VALUE
                && portal.x() - searchX >= -96.0D && portal.x() - searchX <= 96.0D
                && portal.z() - searchZ >= -96.0D && portal.z() - searchZ <= 96.0D)
            .min(java.util.Comparator.comparingDouble(portal ->
                Math.pow(portal.x() - searchX, 2.0D) + Math.pow(portal.z() - searchZ, 2.0D)))
            .orElse(null);
        if (rift == null) {
            BlockPos marker = player.blockPosition();
            if (!level.getBlockState(marker).isAir()) marker = marker.above();
            if (level.getBlockState(marker).isAir()) {
                level.setBlock(marker, ERROR_BLOCK.defaultBlockState(), 3);
                x = marker.getX() + 0.5D;
                y = marker.getY() + 1.0D;
                z = marker.getZ() + 0.5D;
            }
            PORTALS.add(new Portal(level, x, y, z, Long.MAX_VALUE));
        } else {
            x = rift.x(); y = rift.y(); z = rift.z();
        }
        mergeEndingStarted = true;
        mergeLevel = level; mergeX = x; mergeY = y; mergeZ = z;
        mergeStartedAt = ticks; mergeLastRiftAt = ticks;
        betaEventStarted = true;
        nextParadoxSpawnAt = ticks + 20L * 90L;
        for (ServerPlayer online : source.getServer().getPlayerList().getPlayers()) {
            online.sendSystemMessage(Component.literal("§8[СИСТЕМА] §cПРОТОКОЛ СЛИЯНИЯ ЗАПУЩЕН."));
            online.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §7Ты открыл не ту дверь."));
        }
        level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.WITHER_SPAWN,
            net.minecraft.sounds.SoundSource.AMBIENT, 2.0F, 0.55F);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y + 1.0D, z, 120, 1.2D, 1.5D, 1.2D, 0.08D);
        source.sendSuccess(() -> Component.literal("[SYMPTOMS] Концовка «Слияние» запущена. Узел активирован."), false);
        return Command.SINGLE_SUCCESS;
    }

    /** Starts the Fusion world event when the campaign selects that ending. */
    public static void beginFusionEnding(MinecraftServer server) {
        if (mergeEndingStarted) return;
        ServerLevel level = server.overworld();
        BlockPos spawn = level.getRespawnData().pos();
        BlockPos anchor = findSafeSurface(level, spawn.getX(), spawn.getZ());
        mergeEndingStarted = true;
        mergeLevel = level;
        mergeX = anchor.getX() + 0.5D;
        mergeY = anchor.getY();
        mergeZ = anchor.getZ() + 0.5D;
        mergeStartedAt = ticks;
        mergeLastRiftAt = ticks;
        betaEventStarted = true;
        nextParadoxSpawnAt = ticks + 20L * 90L;
        PORTALS.add(new Portal(level, mergeX, mergeY, mergeZ, Long.MAX_VALUE));
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, mergeX, mergeY + 1.0D, mergeZ,
            160, 1.8D, 2.0D, 1.8D, 0.09D);
        level.playSound(null, anchor, net.minecraft.sounds.SoundEvents.WITHER_SPAWN,
            net.minecraft.sounds.SoundSource.AMBIENT, 2.0F, 0.5F);
    }

    // Administrative controls are intentionally restricted to the dedicated server console.
    // In-game players, command blocks, and remote command sources are rejected.
    private static boolean isServerConsole(net.minecraft.commands.CommandSourceStack source) {
        return source.getEntity() == null && "Server".equals(source.getTextName());
    }

    private static int consoleHudMessage(net.minecraft.commands.CommandSourceStack source, String sender, String message) {
        String prefix = switch (sender.toLowerCase(java.util.Locale.ROOT)) {
            case "unknown", "неизвестный" -> "[НЕИЗВЕСТНЫЙ] ";
            case "system", "система", "console" -> "[СИСТЕМА] ";
            default -> {
                source.sendFailure(Component.literal("Отправитель: unknown или system."));
                yield null;
            }
        };
        if (prefix == null) return 0;
        String text = message.trim();
        if (text.isEmpty()) {
            source.sendFailure(Component.literal("Текст сообщения не может быть пустым."));
            return 0;
        }
        if (text.length() > 240) {
            source.sendFailure(Component.literal("Сообщение слишком длинное: максимум 240 символов."));
            return 0;
        }
        source.getServer().getPlayerList().broadcastSystemMessage(Component.literal(prefix + text), false);
        source.sendSuccess(() -> Component.literal("[GLITCH] Сообщение отправлено в HUD всем игрокам."), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int consoleHudPrivateMessage(net.minecraft.commands.CommandSourceStack source, String sender,
            ServerPlayer target, String message) {
        String prefix = switch (sender.toLowerCase(java.util.Locale.ROOT)) {
            case "unknown", "неизвестный" -> "[НЕИЗВЕСТНЫЙ] ";
            case "system", "система", "console" -> "[СИСТЕМА] ";
            default -> {
                source.sendFailure(Component.literal("Отправитель: unknown или system."));
                yield null;
            }
        };
        if (prefix == null) return 0;
        String text = message.trim();
        if (text.isEmpty()) {
            source.sendFailure(Component.literal("Текст сообщения не может быть пустым."));
            return 0;
        }
        if (text.length() > 240) {
            source.sendFailure(Component.literal("Сообщение слишком длинное: максимум 240 символов."));
            return 0;
        }
        target.sendSystemMessage(Component.literal(prefix + text));
        source.sendSuccess(() -> Component.literal("[GLITCH] Личное HUD-сообщение отправлено игроку "
            + target.getGameProfile().name() + "."), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int consoleSpawnParadox(net.minecraft.commands.CommandSourceStack source, ServerPlayer target) {
        ServerLevel level = (ServerLevel) target.level();
        Portal origin = new Portal(level, target.getX(), target.getY(), target.getZ(), ticks + 20L * 150L);
        spawnParadox(origin, target);
        source.sendSuccess(() -> Component.literal("[GLITCH] Парадокс создан рядом с " + target.getGameProfile().name() + "."), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int consoleSpawnPortal(net.minecraft.commands.CommandSourceStack source, ServerPlayer target) {
        spawnPortal((ServerLevel) target.level(), target);
        source.sendSuccess(() -> Component.literal("[GLITCH] Запрошен временный портал рядом с " + target.getGameProfile().name() + "."), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int consoleSpawnAnomaly(net.minecraft.commands.CommandSourceStack source, ServerPlayer target, String anomaly) {
        ANOMALY_COOLDOWNS.remove(target.getUUID());
        switch (anomaly.toLowerCase(java.util.Locale.ROOT)) {
            case "last_light" -> lastLight(target);
            case "observer" -> observer(target);
            case "wrong_time" -> wrongTime(target);
            case "silhouette" -> secondSilhouette(target);
            case "repetition" -> repetition(target);
            case "false_message" -> falseMessage(target);
            case "corrupted_echo" -> corruptedEcho(target);
            case "black_sky" -> blackSky(target);
            default -> {
                source.sendFailure(Component.literal("Неизвестная аномалия. Доступно: last_light, observer, wrong_time, silhouette, repetition, false_message, corrupted_echo, black_sky."));
                return 0;
            }
        }
        source.sendSuccess(() -> Component.literal("[GLITCH] Аномалия " + anomaly + " запущена для " + target.getGameProfile().name() + "."), true);
        return Command.SINGLE_SUCCESS;
    }

    private static void startCutscene(ServerPlayer initiator) {
        MinecraftServer server = initiator.level().getServer();
        ServerLevel level = server.overworld();
        BlockPos spawn = level.getRespawnData().pos();
        // Anchor the entire cinematic to the nearest already-loaded command block.
        // If none exists, keep the normal world-spawn fallback.
        BlockPos commandBlock = findNearestCommandBlock(level, spawn);
        BlockPos sceneCenter = commandBlock != null ? commandBlock : spawn;
        long duration = 20L * 40L;

        // A single command starts the same synchronized cinematic for every online player.
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (CUTSCENES.stream().anyMatch(scene -> scene.player().getUUID().equals(player.getUUID()))) {
                continue;
            }

            // Save the real position before moving the player to the cinematic anchor.
            ServerLevel originalLevel = (ServerLevel) player.level();
            double originX = player.getX();
            double originY = player.getY();
            double originZ = player.getZ();
            float originYaw = player.getYRot();
            float originPitch = player.getXRot();
            Mannequin standIn = EntityTypes.MANNEQUIN.create(originalLevel, EntitySpawnReason.COMMAND);
            if (standIn != null) {
                standIn.setPos(player.getX(), player.getY(), player.getZ());
                standIn.setYRot(player.getYRot());
                standIn.setYHeadRot(player.getYRot());
                // Use the exact authenticated profile (including its skin properties) for each player's stand-in.
                standIn.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
                standIn.setSilent(true);
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    ItemStack stack = player.getItemBySlot(slot);
                    if (!stack.isEmpty()) standIn.setItemSlot(slot, stack.copy());
                }
                originalLevel.addFreshEntity(standIn);
            }

            player.teleportTo(level, sceneCenter.getX() + 0.5D, sceneCenter.getY(), sceneCenter.getZ() + 0.5D,
                Set.of(), level.getRespawnData().yaw(), 0.0F, false);
            player.addEffect(new MobEffectInstance(GlitchEffects.CUTSCENE, (int) duration, 0, false, false, false));
            // Hide the real player model while the visible mannequin stand-in remains in the scene.
            player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, (int) duration, 0, false, false, false));
            CUTSCENES.add(new Cutscene(player, originalLevel, originX, originY, originZ, originYaw, originPitch, level, sceneCenter, standIn, ticks, ticks + duration));
        }

        // Play the intro sound once; it is broadcast to everyone at the shared scene location.
        level.playSound(null, sceneCenter, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
            net.minecraft.sounds.SoundSource.AMBIENT, 1.4F, 0.65F);
    }

    private static int testAnomaly(net.minecraft.commands.CommandSourceStack source, String anomaly) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        // Manual test commands intentionally bypass both day unlocks and anomaly cooldowns.
        ANOMALY_COOLDOWNS.remove(player.getUUID());
        switch (anomaly) {
            case "last_light" -> lastLight(player);
            case "observer" -> observer(player);
            case "wrong_time" -> wrongTime(player);
            case "silhouette" -> secondSilhouette(player);
            case "repetition" -> repetition(player);
            case "false_message" -> falseMessage(player);
            case "corrupted_echo" -> corruptedEcho(player);
            case "black_sky" -> blackSky(player);
            default -> { return 0; }
        }
        source.sendSuccess(() -> Component.literal("§a[GLITCH] Тест аномалии запущен: " + anomaly), false);
        return Command.SINGLE_SUCCESS;
    }


    private static void beginEntryScene(ServerPlayer player, MinecraftServer server) {
        if (player == null || !player.isAlive()) return;
        ServerLevel level = (ServerLevel) player.level();
        double tx = player.getX();
        double ty = player.getY();
        double tz = player.getZ();
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        double radians = Math.toRadians(yaw);
        int variant = server.overworld().getRandom().nextInt(3);
        double sx = tx + Math.sin(radians) * 1.55D;
        double sz = tz - Math.cos(radians) * 1.55D;
        double sy = ty + 0.04D;
        if (variant == 1) {
            sx = tx + Math.sin(radians) * 0.75D;
            sz = tz - Math.cos(radians) * 0.75D;
            sy = ty + 1.15D;
        } else if (variant == 2) {
            sx = tx + Math.sin(radians) * 1.35D + Math.cos(radians) * 0.65D;
            sz = tz - Math.cos(radians) * 1.35D + Math.sin(radians) * 0.65D;
            sy = ty + 0.12D;
        }
        // A hidden armor stand becomes a temporary camera offset to the player's side.
        var camera = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
        if (camera == null) return;
        double cameraX = tx + 2.8D, cameraY = ty + 1.65D, cameraZ = tz + 2.8D;
        camera.setPos(cameraX, cameraY, cameraZ);
        camera.setNoGravity(true);
        camera.setInvisible(true);
        camera.setSilent(true);
        float cameraYaw = (float)(Math.toDegrees(Math.atan2(tz - cameraZ, tx - cameraX)) - 90.0D);
        float cameraPitch = (float)-Math.toDegrees(Math.atan2(ty + 0.9D - cameraY,
            Math.sqrt((tx - cameraX) * (tx - cameraX) + (tz - cameraZ) * (tz - cameraZ))));
        camera.setYRot(cameraYaw); camera.setXRot(cameraPitch); camera.setYHeadRot(cameraYaw);
        level.addFreshEntity(camera);
        player.setCamera(camera);
        // The player is staged beside the portal, then moves back to the exact saved position.
        player.teleportTo(level, sx, sy, sz, Set.of(), yaw, pitch, false);
        player.setDeltaMovement(0.0D, 0.0D, 0.0D);
        ENTRY_SCENES.removeIf(scene -> scene.player().getUUID().equals(player.getUUID()));
        ENTRY_SCENES.add(new EntryScene(player, level, camera, tx, ty, tz, sx, sy, sz,
            cameraX, cameraY, cameraZ, yaw, pitch, variant, ticks));
        level.playSound(null, BlockPos.containing(tx, ty, tz),
            net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASS.value(),
            net.minecraft.sounds.SoundSource.AMBIENT, 0.65F, 0.42F);
    }

    private static void tickEntryScenes(MinecraftServer server) {
        for (int i = ENTRY_SCENES.size() - 1; i >= 0; i--) {
            EntryScene scene = ENTRY_SCENES.get(i);
            ServerPlayer player = scene.player();
            if (player.isRemoved() || !player.isAlive() || player.level() != scene.level()
                || !server.getPlayerList().getPlayers().contains(player)) {
                scene.camera().discard();
                ENTRY_SCENES.remove(i);
                continue;
            }
            long elapsed = ticks - scene.startedAt();
            double returnT = Math.max(0.0D, Math.min(1.0D, (elapsed - 62.0D) / 14.0D));
            double camX = scene.cameraX() + (scene.targetX() - scene.cameraX()) * returnT;
            double camY = scene.cameraY() + (scene.targetY() + 1.62D - scene.cameraY()) * returnT;
            double camZ = scene.cameraZ() + (scene.targetZ() - scene.cameraZ()) * returnT;
            scene.camera().setPos(camX, camY, camZ);
            double lookX = scene.targetX() - camX, lookY = scene.targetY() + 0.9D - camY, lookZ = scene.targetZ() - camZ;
            float camYaw = (float)(Math.toDegrees(Math.atan2(lookZ, lookX)) - 90.0D);
            float camPitch = (float)-Math.toDegrees(Math.atan2(lookY, Math.sqrt(lookX * lookX + lookZ * lookZ)));
            scene.camera().setYRot(camYaw); scene.camera().setXRot(camPitch);
            if (elapsed >= 76L) {
                player.teleportTo(scene.level(), scene.targetX(), scene.targetY(), scene.targetZ(),
                    Set.of(), scene.yaw(), scene.pitch(), false);
                player.setCamera(player);
                scene.camera().discard();
                scene.level().playSound(null, BlockPos.containing(scene.targetX(), scene.targetY(), scene.targetZ()),
                    net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.7F, 0.55F);
                ENTRY_SCENES.remove(i);
                continue;
            }

            // The monochrome rift opens first, then the player is drawn through it.
            double open = Math.min(1.0D, elapsed / 12.0D);
            double close = elapsed < 54L ? 1.0D : Math.max(0.0D, (76.0D - elapsed) / 22.0D);
            double radius = (0.18D + 0.92D * open) * Math.max(0.08D, close);
            double cx = scene.targetX();
            double cy = scene.targetY() + 0.95D;
            double cz = scene.targetZ();
            double facing = Math.toRadians(scene.yaw());
            for (int n = 0; n < 12; n++) {
                double angle = (Math.PI * 2.0D * n / 12.0D) + elapsed * 0.105D;
                double side = Math.sin(angle) * radius;
                double up = Math.cos(angle) * radius * 1.55D;
                double px = cx + Math.cos(facing) * side;
                double pz = cz + Math.sin(facing) * side;
                scene.level().sendParticles((n & 1) == 0 ? WHITE : BLACK,
                    px, cy + up, pz, 1, 0.0D, 0.015D, 0.0D, 0.0D);
                if (n % 3 == 0) {
                    scene.level().sendParticles(ParticleTypes.REVERSE_PORTAL,
                        px, cy + up, pz, 2, 0.025D, 0.04D, 0.025D, 0.015D);
                }
            }
            scene.level().sendParticles(ParticleTypes.SMOKE, cx, cy, cz, 2, 0.18D, 0.45D, 0.18D, 0.008D);

            if (elapsed >= 12L && elapsed < 54L) {
                double t = (elapsed - 12.0D) / 42.0D;
                double eased = 1.0D - Math.pow(1.0D - t, 3.0D);
                double x = scene.startX() + (scene.targetX() - scene.startX()) * eased;
                double y = scene.startY() + (scene.targetY() - scene.startY()) * eased;
                double z = scene.startZ() + (scene.targetZ() - scene.startZ()) * eased;
                if (scene.variant() == 1) {
                    y += Math.sin(Math.PI * t) * 0.32D;
                } else if (scene.variant() == 2) {
                    double pulse = Math.sin(t * Math.PI * 3.0D) * (1.0D - t) * 0.12D;
                    x += Math.cos(facing) * pulse;
                    z += Math.sin(facing) * pulse;
                }
                player.teleportTo(scene.level(), x, y, z, Set.of(), scene.yaw(), scene.pitch(), false);
                player.setDeltaMovement(0.0D, 0.0D, 0.0D);
                if (elapsed % 4L == 0L) {
                    scene.level().sendParticles(ParticleTypes.END_ROD,
                        x, y + 0.9D, z, 3, 0.16D, 0.38D, 0.16D, 0.015D);
                }
            }
        }
    }

    private static void tick(MinecraftServer server) {
        ticks++;
        // Process arrivals only after PlayerList has completed initial world placement.
        for (ServerPlayer joining : server.getPlayerList().getPlayers()) {
            if (PENDING_ENTRY_SCENES.remove(joining.getUUID()) && joining.isAlive()) {
                beginEntryScene(joining, server);
            }
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            // Re-apply the effect if milk or another cleanse removed its active instance.
            if (PERMANENT_GLITCH_PLAYERS.contains(p.getUUID()) && !p.hasEffect(GlitchEffects.GLITCH)) {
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
            // Beta no longer forcibly returns visitors after a timed minute.
            // Leaving is a deliberate action through the visible return rift.

        }
        tickEntryScenes(server);
        tickBetaAnomalies(server);
        tickParadoxes(server);
        tickMergeEnding(server);
        handlePermanentBetaPortals(server);
        handleBetaExitPortal(server);
        for (int i = PORTALS.size() - 1; i >= 0; i--) {
            Portal portal = PORTALS.get(i);
            if (portal.expiresAt() != Long.MAX_VALUE && server.overworld().getGameTime() > portal.expiresAt()) { PORTALS.remove(i); continue; }
            drawPortal(portal);
            for (ServerPlayer player : portal.level().players()) {
                if (player.distanceToSqr(portal.x(), portal.y(), portal.z()) < 2.8 * 2.8) {
                    teleportBeta(player);
                    if (portal.expiresAt() != Long.MAX_VALUE) PORTALS.remove(i);
                    break;
                }
            }
        }

        for (int i = CUTSCENES.size() - 1; i >= 0; i--) {
            Cutscene scene = CUTSCENES.get(i);
            ServerPlayer player = scene.player();
            if (!player.isAlive() || player.isRemoved() || player.level() != scene.level()
                || ticks >= scene.endsAt()) {
                if (!player.isRemoved() && player.level() == scene.level()) {
                    player.teleportTo(scene.originLevel(), scene.originX(), scene.originY(), scene.originZ(),
                        Set.of(), scene.originYaw(), scene.originPitch(), false);
                }
                if (scene.standIn() != null) scene.standIn().discard();
                if (!player.isRemoved()) {
                    player.removeEffect(GlitchEffects.CUTSCENE);
                    player.removeEffect(MobEffects.INVISIBILITY);
                    // Start the arrival sequence immediately after the intro returns the player to the world.\n                    PENDING_ENTRY_SCENES.add(player.getUUID());
                }
                CUTSCENES.remove(i);
                if (CUTSCENES.isEmpty()) {
                    // Unlock the custom arrival only after the intro has actually finished.
                    GlitchStory.unlockEntryScene();
                    if (!betaEventStarted) activateBetaEvent(server, scene.level(), scene.center());
                }
                continue;
            }
            long elapsed = ticks - scene.startedAt();
            ServerLevel sceneLevel = scene.level();
            double cx = scene.center().getX() + 0.5D;
            double cy = scene.center().getY();
            double cz = scene.center().getZ() + 0.5D;

            // The transmission is delivered privately during the cinematic, not at world startup.
            if (elapsed <= 1L) {
                player.sendSystemMessage(Component.literal("§8[СИГНАЛ / 01] §7…приём… приём…"));
                // A low, distant pulse under the first transmission.
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASS.value(),
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.35F, 0.45F);
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.25F, 0.35F);
                player.sendSystemMessage(Component.literal("§8[СИГНАЛ / 01] §fЕсли кто-нибудь слышит это — не подходите к узлу."));
            }

            // Scene 1 (0-5s): hard blackout is rendered client-side; keep everyone anchored.
            if (elapsed < 100L) continue;

            // Scene 2 (5-12s): an observer appears behind the players, then watches silently.
            if (elapsed == 100L) {
                player.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §7Вы не должны были его активировать."));
                player.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §7Подождите… вас там несколько!"));
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.ENDERMAN_STARE,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.8F, 0.55F);
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASS.value(),
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.55F, 0.35F);
                spawnAnomalyMannequin(player, 10.0D, 2.0D, 130L);
                sceneLevel.playSound(null, scene.center(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.9F, 0.42F);
            }
            if (elapsed >= 100L && elapsed < 240L) {
                double phase = (elapsed - 100L) / 140.0D;
                double angle = phase * Math.PI * 1.15D - Math.PI * 0.58D;
                double radius = 7.5D + Math.sin(phase * Math.PI) * 1.2D;
                double x = cx + Math.cos(angle) * radius;
                double z = cz + Math.sin(angle) * radius;
                double y = cy + 2.2D + Math.sin(phase * Math.PI) * 0.8D;
                float yaw = (float)(Math.toDegrees(Math.atan2(cz - z, cx - x)) - 90.0D);
                player.teleportTo(sceneLevel, x, y, z, Set.of(), yaw, -5.0F, false);
                if (ticks % 8L == 0L) sceneLevel.sendParticles(ParticleTypes.ASH, cx, cy + 1.0D, cz,
                    8, 2.0D, 1.0D, 2.0D, 0.005D);
                continue;
            }

            // Scene 3 (12-22s): time desynchronizes; the camera freezes and the world flickers.
            if (elapsed == 240L) {
                player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §7Временная метка не совпадает."));
                player.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §7Нет. Нет. Нет. Это не тот момент."));
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.9F, 0.35F);
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASS.value(),
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.7F, 0.25F);
                sceneLevel.playSound(null, scene.center(), net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),
                    net.minecraft.sounds.SoundSource.AMBIENT, 1.5F, 0.55F);
            }
            if (elapsed >= 240L && elapsed < 440L) {
                double angle = Math.sin(elapsed * 0.012D) * 0.10D;
                double x = cx + Math.cos(angle) * 5.2D;
                double z = cz + Math.sin(angle) * 5.2D;
                float yaw = (float)(Math.toDegrees(Math.atan2(cz - z, cx - x)) - 90.0D);
                float pitch = (elapsed / 12L % 2L == 0L) ? -2.0F : 4.0F;
                player.teleportTo(sceneLevel, x, cy + 2.7D, z, Set.of(), yaw, pitch, false);
                if (ticks % 5L == 0L) {
                    sceneLevel.sendParticles(ParticleTypes.END_ROD, cx, cy + 1.5D, cz, 12, 2.8D, 1.4D, 2.8D, 0.0D);
                    sceneLevel.sendParticles(ParticleTypes.SMOKE, cx, cy + 1.0D, cz, 10, 2.0D, 1.0D, 2.0D, 0.01D);
                }
                continue;
            }

            // Scene 4 (22-34s): the command node destabilizes under a growing rift.
            if (elapsed == 440L) {
                player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §cНАРУШЕНИЕ ОГРАНИЧЕНИЯ ОБНАРУЖЕНО."));
                player.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §7Оно смотрит сквозь вас. Не оборачивайтесь."));
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.WITHER_SPAWN,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.45F, 0.65F);
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.ENDERMAN_STARE,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.5F, 0.7F);
                sceneLevel.playSound(null, scene.center(), net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER,
                    net.minecraft.sounds.SoundSource.WEATHER, 2.2F, 0.55F);
            }
            if (elapsed >= 440L && elapsed < 680L) {
                double progress = (elapsed - 440L) / 240.0D;
                double angle = progress * Math.PI * 3.2D;
                double radius = 8.0D - progress * 3.0D;
                double x = cx + Math.cos(angle) * radius;
                double z = cz + Math.sin(angle) * radius;
                double y = cy + 2.4D + Math.sin(angle * 1.7D) * 0.65D;
                float yaw = (float)(Math.toDegrees(Math.atan2(cz - z, cx - x)) - 90.0D);
                player.teleportTo(sceneLevel, x, y, z, Set.of(), yaw, -8.0F, false);
                if (ticks % 3L == 0L) {
                    int count = 5 + (int)(progress * 18.0D);
                    sceneLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, cx, cy + 1.4D, cz, count, 1.0D + progress, 1.2D, 1.0D + progress, 0.04D);
                    sceneLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, cx, cy + 1.2D, cz, count, 1.3D, 1.0D, 1.3D, 0.08D);
                }
                continue;
            }

            // Scene 5 (34-40s): contact. Slow push-in toward the damaged command node.
            if (elapsed == 680L) {
                player.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §7Я пытался удержать дверь закрытой."));
                player.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §fТеперь оно знает ваше имя."));
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.PORTAL_TRAVEL,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.75F, 0.45F);
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASS.value(),
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.9F, 0.3F);
            }
            if (elapsed == 790L) {
                player.sendSystemMessage(Component.literal("§8[СИГНАЛ / 01] §cСОЕДИНЕНИЕ ПОТЕРЯНО."));
                player.sendSystemMessage(Component.literal("§8[???] §7Первый контакт завершён. Следующий — уже не предупреждение."));
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.WITHER_SPAWN,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.65F, 0.45F);
                sceneLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.PORTAL_TRAVEL,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.5F, 0.35F);
            }
            double progress = (elapsed - 680L) / 120.0D;
            double radius = 5.0D - Math.min(1.0D, progress) * 2.2D;
            double angle = Math.PI * 1.5D + progress * Math.PI * 0.45D;
            double x = cx + Math.cos(angle) * radius;
            double z = cz + Math.sin(angle) * radius;
            float yaw = (float)(Math.toDegrees(Math.atan2(cz - z, cx - x)) - 90.0D);
            player.teleportTo(sceneLevel, x, cy + 2.1D, z, Set.of(), yaw, -4.0F, false);
            if (ticks % 5L == 0L) sceneLevel.sendParticles(ParticleTypes.PORTAL, cx, cy + 1.0D, cz,
                18, 1.1D, 1.2D, 1.1D, 0.025D);
        }

        for (int i = REPETITIONS.size() - 1; i >= 0; i--) {
            Repetition repetition = REPETITIONS.get(i);
            if (!repetition.player.isAlive() || repetition.player.isRemoved()) {
                REPETITIONS.remove(i);
                continue;
            }
            if (ticks >= repetition.nextAt) {
                Component echo = Component.literal("§8[СИСТЕМА] Повтор обнаружен.");
                repetition.player.sendSystemMessage(echo);
                ((ServerLevel)repetition.player.level()).playSound(null, repetition.player.blockPosition(),
                    net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.65F, 0.55F);
                repetition.remaining--;
                if (repetition.remaining <= 0) REPETITIONS.remove(i);
                else repetition.nextAt = ticks + 20L;
            }
        }

        for (int i = OBSERVERS.size() - 1; i >= 0; i--) {
            Observer observer = OBSERVERS.get(i);
            if (ticks >= observer.expiresAt() || !observer.target().isAlive()
                || observer.phantom().level() != observer.target().level()) {
                observer.phantom().discard();
                OBSERVERS.remove(i);
                continue;
            }
            // Keep the figure planted at its spawn point; only its gaze tracks the player.
            double dx = observer.target().getX() - observer.phantom().getX();
            double dz = observer.target().getZ() - observer.phantom().getZ();
            float yaw = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
            observer.phantom().setYRot(yaw);
            observer.phantom().setYHeadRot(yaw);
            observer.phantom().setYBodyRot(yaw);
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
            if (!online.isEmpty() && Math.random() < 0.25D) {
                ServerPlayer chosen = online.get((int)(Math.random() * online.size()));
                triggerRandomAnomaly(chosen);
            }
        }
    }


    private static void triggerRandomAnomaly(ServerPlayer p) {
        long day = p.level().getGameTime() / 24_000L;
        List<Integer> unlocked = new ArrayList<>();
        if (day >= 10) unlocked.add(1);   // Последний свет
        if (day >= 28) unlocked.add(3);   // Наблюдатель
        if (day >= 46) unlocked.add(4);   // Неправильное время
        if (day >= 64) unlocked.add(6);   // Второй силуэт
        if (day >= 82) unlocked.add(10);  // Повреждённое эхо
        if (day >= 100) unlocked.add(7);  // Повтор
        if (day >= 119) unlocked.add(8);  // Ложное сообщение
        if (day >= 138) unlocked.add(12); // Чёрное небо
        if (unlocked.isEmpty()) return;

        int anomaly = unlocked.get((int)(Math.random() * unlocked.size()));
        switch (anomaly) {
            case 1 -> lastLight(p);
            case 3 -> observer(p);
            case 4 -> wrongTime(p);
            case 6 -> secondSilhouette(p);
            case 7 -> repetition(p);
            case 8 -> falseMessage(p);
            case 10 -> corruptedEcho(p);
            case 12 -> blackSky(p);
            default -> { }
        }
    }

    private static void trigger(ServerPlayer p) {
        long day = p.level().getGameTime() / 24_000L;
        List<Integer> unlocked = new ArrayList<>();
        if (day >= 10) unlocked.add(1);   // Последний свет
        if (day >= 28) unlocked.add(3);   // Наблюдатель
        if (day >= 46) unlocked.add(4);   // Неправильное время
        if (day >= 64) unlocked.add(6);   // Второй силуэт
        if (day >= 82) unlocked.add(10);  // Повреждённое эхо
        if (day >= 100) unlocked.add(7);  // Повтор
        if (day >= 119) unlocked.add(8);  // Ложное сообщение
        if (day >= 138) unlocked.add(12); // Чёрное небо
        int choice = (int)(Math.random() * (3 + unlocked.size()));
        if (choice == 0) { spawnPortal((ServerLevel)p.level(), p); return; }
        if (choice == 1) { applyBug(p); return; }
        if (choice == 2) { spawnEcho(p); return; }
        switch (unlocked.get(choice - 3)) {
            case 1 -> lastLight(p);
            case 3 -> observer(p);
            case 4 -> wrongTime(p);
            case 6 -> secondSilhouette(p);
            case 7 -> repetition(p);
            case 8 -> falseMessage(p);
            case 10 -> corruptedEcho(p);
            case 12 -> blackSky(p);
            default -> spawnEcho(p);
        }
    }

    private static boolean anomalyReady(ServerPlayer p) {
        long until = ANOMALY_COOLDOWNS.getOrDefault(p.getUUID(), 0L);
        if (ticks < until) return false;
        ANOMALY_COOLDOWNS.put(p.getUUID(), ticks + 900L);
        return true;
    }

    private static void lastLight(ServerPlayer p) {
        if (!anomalyReady(p)) return;
        ServerLevel level = (ServerLevel)p.level();
        BlockPos origin = p.blockPosition();
        int found = 0;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-8, -4, -8), origin.offset(8, 4, 8))) {
            if (level.getBlockState(pos).getLightEmission() > 0) {
                level.sendParticles(ParticleTypes.SMOKE, pos.getX()+0.5, pos.getY()+0.8, pos.getZ()+0.5, 8, 0.18, 0.25, 0.18, 0.005);
                level.sendParticles(ParticleTypes.ASH, pos.getX()+0.5, pos.getY()+0.8, pos.getZ()+0.5, 5, 0.15, 0.2, 0.15, 0.005);
                if (++found >= 3) break;
            }
        }
        p.sendSystemMessage(Component.literal("§8[?] Свет на мгновение погас…"));
    }

    private static void observer(ServerPlayer p) {
        if (!anomalyReady(p)) return;
        spawnAnomalyMannequin(p, 20.0 + Math.random()*8.0, 0.0, 20L*5L);
        p.sendSystemMessage(Component.literal("§8[?] Кажется, кто-то наблюдает за тобой."));
    }

    private static void wrongTime(ServerPlayer p) {
        if (!anomalyReady(p)) return;
        long falseTime = (p.level().getGameTime() + 6_000L + (long)(Math.random()*12_000L)) % 24_000L;
        long hours = (falseTime / 1_000L + 6L) % 24L;
        long minutes = (falseTime % 1_000L) * 60L / 1_000L;
        String displayedTime = String.format("%02d:%02d", hours, minutes);
        Component warning = Component.literal("§8[СИСТЕМА] Время: " + displayedTime);
        // Show the false clock in the action bar as well as chat so the anomaly is hard to miss.
        p.sendSystemMessage(warning);
    }

    private static void secondSilhouette(ServerPlayer p) {
        if (!anomalyReady(p)) return;
        spawnAnomalyMannequin(p, 3.0 + Math.random()*3.0, 0.0, 20L*8L);
        p.sendSystemMessage(Component.literal("§8[?] Ты заметил движение краем глаза."));
    }

    private static void repetition(ServerPlayer p) {
        if (!anomalyReady(p)) return;
        REPETITIONS.removeIf(r -> r.player.getUUID().equals(p.getUUID()));
        p.sendSystemMessage(Component.literal("§8§l[СИСТЕМА] §7Повтор обнаружен."));
        p.sendSystemMessage(Component.literal("§8[СИСТЕМА] §o…Повтор обнаружен."));
        ((ServerLevel)p.level()).playSound(null, p.blockPosition(),
            net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
            net.minecraft.sounds.SoundSource.AMBIENT, 0.9F, 0.45F);
        // Three delayed echoes follow the initial message; this sequence has its own cooldown.
        REPETITIONS.add(new Repetition(p, ticks + 20L, 5));
    }

    private static void falseMessage(ServerPlayer p) {
        if (!anomalyReady(p)) return;
        p.sendSystemMessage(Component.literal("§8[СИСТЕМА] §7Последнее действие не было записано."));
    }

    private static void corruptedEcho(ServerPlayer p) {
        if (!anomalyReady(p)) return;
        spawnEcho(p);
        ((ServerLevel)p.level()).sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY()+1.0, p.getZ(), 45, 1.2, 1.0, 1.2, 0.08);
        p.sendSystemMessage(Component.literal("§5[GLITCH] Синхронизация копий нарушена."));
    }

    private static void blackSky(ServerPlayer p) {
        if (!anomalyReady(p)) return;
        ServerLevel level = (ServerLevel)p.level();
        p.addEffect(new MobEffectInstance(GlitchEffects.GLITCH, 20 * 35, 1, false, false, false));
        level.sendParticles(ParticleTypes.ASH, p.getX(), p.getY() + 8.0D, p.getZ(), 36, 12, 2, 12, 0.006D);
        // Synchronize the same sky anomaly for everyone currently in this dimension.
        for (ServerPlayer viewer : level.players()) {
            ServerPlayNetworking.send(viewer, new SoulGemPayloads.BlackSky(35));
        }
        p.sendSystemMessage(Component.literal("§8[?] §7В небе появились чёрные провалы…"));
    }

    // A Paradox emerges from a temporary rift, hunts one player for ten minutes,
    // and returns to Beta after three kills or when its hunt expires.
    private static void tickParadoxes(MinecraftServer server) {
        for (int i = PARADOXES.size() - 1; i >= 0; i--) {
            ParadoxHunt hunt = PARADOXES.get(i);
            ServerPlayer target = server.getPlayerList().getPlayer(hunt.targetId);
            if (target == null || !target.isAlive() || ticks >= hunt.expiresAt || hunt.kills >= 3) {
                hunt.entity.discard();
                PARADOXES.remove(i);
                continue;
            }
            if (hunt.entity.level() != target.level()) {
                hunt.entity.discard();
                PARADOXES.remove(i);
                continue;
            }
            double dx = target.getX() - hunt.entity.getX();
            double dz = target.getZ() - hunt.entity.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > 0.08D) {
                double desiredSpeed = distance < 2.8D ? 0.018D
                    : distance < 7.0D ? 0.045D : 0.105D;
                hunt.speed += (desiredSpeed - hunt.speed) * 0.035D;
                double desiredYaw = Math.atan2(-dx, dz) * 180.0D / Math.PI;
                double yawDelta = desiredYaw - hunt.entity.getYRot();
                while (yawDelta > 180.0D) yawDelta -= 360.0D;
                while (yawDelta < -180.0D) yawDelta += 360.0D;
                float turn = (float)Math.max(-4.0D, Math.min(4.0D, yawDelta * 0.12D));
                hunt.entity.setYRot(hunt.entity.getYRot() + turn);
                hunt.driftPhase += 0.075D;
                double side = Math.sin(hunt.driftPhase) * 0.009D;
                double nx = dx / distance, nz = dz / distance;
                double moveX = nx * hunt.speed - nz * side;
                double moveZ = nz * hunt.speed + nx * side;
                double moveY = (target.getY() - hunt.entity.getY()) * 0.035D
                    + Math.sin(hunt.driftPhase * 0.55D) * 0.0025D;
                hunt.entity.setPos(hunt.entity.getX() + moveX,
                    hunt.entity.getY() + moveY, hunt.entity.getZ() + moveZ);
            } else {
                hunt.speed *= 0.92D;
            }
            ServerLevel level = (ServerLevel) target.level();
            renderParadoxFragments(level, hunt);
            boolean blueSouls = GlitchStory.getCampaignDay() >= 75;
            if (blueSouls) level.sendParticles(ParticleTypes.SOUL, hunt.entity.getX(), hunt.entity.getY() + 1.0D,
                hunt.entity.getZ(), 3, 0.3D, 0.55D, 0.3D, 0.01D);
            if (distance < 1.8D && ticks >= hunt.nextAttackAt) {
                hunt.nextAttackAt = ticks + 30L;
                hunt.lastAttackAt = ticks;
                target.hurtServer(level, level.damageSources().magic(), 5.0F);
            }
        }

        if (ticks >= nextBetaParadoxSpawnAt) {
            nextBetaParadoxSpawnAt = ticks + 20L * 60L * 4L;
            ServerLevel beta = server.getLevel(BETA);
            if (beta != null) {
                for (ServerPlayer betaPlayer : List.copyOf(beta.players())) {
                    boolean alreadyHunted = PARADOXES.stream().anyMatch(h -> h.targetId.equals(betaPlayer.getUUID()));
                    if (!alreadyHunted) {
                        spawnBetaParadox(betaPlayer);
                        break;
                    }
                }
            }
        }
        if (ticks < nextParadoxSpawnAt || !PARADOXES.isEmpty()) return;
        nextParadoxSpawnAt = ticks + 20L * 60L * 5L;
        // Prefer the permanent rift created by /cutscene. Temporary lore rifts remain valid sources too.
        Portal emergence = PORTALS.stream()
            .filter(portal -> portal.level() != null && !portal.level().dimension().equals(BETA)
                && portal.expiresAt() == Long.MAX_VALUE)
            .findFirst().orElse(null);
        if (emergence == null) {
            emergence = PORTALS.stream()
                .filter(portal -> portal.level() != null && !portal.level().dimension().equals(BETA))
                .findFirst().orElse(null);
        }
        if (emergence != null) {
            Portal source = emergence;
            ServerPlayer target = source.level().players().stream()
                .filter(p -> p.isAlive() && p.distanceToSqr(source.x(), source.y(), source.z()) < 72.0D * 72.0D)
                .min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(source.x(), source.y(), source.z())))
                .orElse(null);
            if (target != null) spawnParadox(source, target);
        }
    }

    // Render only broken fragments arranged into a rough silhouette of the selected form.
    // The vanilla mob model remains invisible and is used only as a server-side anchor.
    private static void renderParadoxFragments(ServerLevel level, ParadoxHunt hunt) {
        Entity entity = hunt.entity;
        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();
        double yaw = Math.toRadians(entity.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double sx = Math.cos(yaw);
        double sz = Math.sin(yaw);
        DustParticleOptions dark = new DustParticleOptions(0x17121F, 1.25F);
        DustParticleOptions pale = new DustParticleOptions(0xB9AFCB, 0.8F);

        if (hunt.form < 20) {
            // Upright, fractured humanoid / monster silhouette.
            double[][] points = {
                {0,0.25,0},{0,0.65,0},{0,1.05,0},{0,1.45,0},{0,1.8,0},
                {-0.42,1.35,0},{0.42,1.35,0},{-0.62,0.95,0},{0.62,0.95,0},
                {-0.22,0.15,0},{0.22,0.15,0},{-0.28,-0.25,0},{0.28,-0.25,0}
            };
            for (int i=0;i<points.length;i++) {
                double px=x+sx*points[i][0]+fx*points[i][2];
                double pz=z+sz*points[i][0]+fz*points[i][2];
                level.sendParticles((i%3==0)?pale:dark,px,y+points[i][1],pz,1,0.035,0.045,0.035,0.0);
            }
        } else if (hunt.form < 44) {
            // Animal silhouettes: low spine, distinct head, four broken legs and tail.
            for (int i=0;i<5;i++) {
                double along=-0.55+i*0.28;
                level.sendParticles(i%2==0?pale:dark,x+fx*along,y+0.72+(i%2)*0.08,z+fz*along,
                    1,0.04,0.05,0.04,0.0);
            }
            level.sendParticles(pale,x+fx*0.92,y+0.92,z+fz*0.92,2,0.07,0.08,0.07,0.0);
            level.sendParticles(dark,x-fx*0.9,y+0.7,z-fz*0.9,2,0.06,0.06,0.06,0.0);
            for (double front : new double[]{-0.38,0.42}) for (double side : new double[]{-0.3,0.3}) {
                level.sendParticles(dark,x+fx*front+sx*side,y+0.28,z+fz*front+sz*side,
                    1,0.035,0.06,0.035,0.0);
            }
            if (hunt.form == 25 || hunt.form == 26 || hunt.form == 42) {
                level.sendParticles(pale,x+sx*0.45,y+1.15,z+sz*0.45,3,0.12,0.18,0.12,0.0);
            }
        } else {
            // Object-like forms are made from broken corners, edges and a hollow core.
            for (int i=0;i<8;i++) {
                double a=i*Math.PI/4.0+ticks*0.025;
                double radius=(hunt.form==48)?0.72:0.58;
                double px=x+Math.cos(a)*radius;
                double pz=z+Math.sin(a)*radius;
                level.sendParticles(i%2==0?pale:dark,px,y+0.75+Math.sin(a*2.0)*0.48,pz,
                    1,0.025,0.04,0.025,0.0);
            }
            level.sendParticles(dark,x,y+0.75,z,3,0.13,0.13,0.13,0.0);
        }
        if (ticks % 4L == 0L) {
            level.sendParticles(ParticleTypes.REVERSE_PORTAL,x,y+0.8,z,2,0.35,0.5,0.35,0.015);
        }
    }

    private static void spawnParadox(Portal portal, ServerPlayer target) {
        ServerLevel level = portal.level();
        int form = (int)Math.floor(Math.random() * PARADOX_FORMS.size());
        Entity paradox = createParadoxForm(level, target, form);
        if (paradox == null) return;
        paradox.setPos(portal.x(), portal.y(), portal.z());
        paradox.setYRot(target.getYRot());
        paradox.setSilent(true);
        level.addFreshEntity(paradox);
        PARADOXES.add(new ParadoxHunt(paradox, target.getUUID(), ticks + 20L * 60L * 10L, form));
        level.playSound(null, BlockPos.containing(portal.x(), portal.y(), portal.z()),
            net.minecraft.sounds.SoundEvents.WITHER_SPAWN, net.minecraft.sounds.SoundSource.HOSTILE, 0.8F, 0.55F);
        target.sendSystemMessage(Component.literal("§8[СИСТЕМА] §7ПАРАДОКС: " + PARADOX_FORMS.get(form).name() + " зафиксирован."));
    }

    private static Entity createParadoxForm(ServerLevel level, ServerPlayer target, int form) {
        EntityType<?> type = PARADOX_FORMS.get(Math.floorMod(form, PARADOX_FORMS.size())).type();
        Entity entity = type.create(level, EntitySpawnReason.COMMAND);
        if (entity == null) return null;
        if (entity instanceof Mannequin mannequin) {
            mannequin.setComponent(DataComponents.PROFILE, ResolvableProfile.createUnresolved(target.getUUID()));
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack stack = target.getItemBySlot(slot);
                if (!stack.isEmpty()) mannequin.setItemSlot(slot, stack.copy());
            }
        }
        if (entity instanceof Mob mob) {
            mob.setNoAi(true);
            mob.setPersistenceRequired();
        }
        // Use the real vanilla mob model, but make it impossible to kill.
        // The hunt controller owns its movement and removes it when the hunt ends.
        entity.setInvisible(false);
        entity.setSilent(true);
        return entity;
    }

    private static void spawnBetaParadox(ServerPlayer target) {
        ServerLevel level = (ServerLevel) target.level();
        double angle = Math.random() * Math.PI * 2.0D;
        double distance = 14.0D + Math.random() * 10.0D;
        double x = target.getX() + Math.cos(angle) * distance;
        double z = target.getZ() + Math.sin(angle) * distance;
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            BlockPos.containing(x, target.getY(), z));
        int form = (int)Math.floor(Math.random() * PARADOX_FORMS.size());
        Entity paradox = createParadoxForm(level, target, form);
        if (paradox == null) return;
        paradox.setPos(ground.getX() + 0.5D, ground.getY(), ground.getZ() + 0.5D);
        level.addFreshEntity(paradox);
        PARADOXES.add(new ParadoxHunt(paradox, target.getUUID(), ticks + 20L * 60L * 10L, form));
        target.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §7В тумане движется " + PARADOX_FORMS.get(form).name() + ". Не стой на месте."));
    }

    private static void recordParadoxKill(ServerPlayer player) {
        for (int i = PARADOXES.size() - 1; i >= 0; i--) {
            ParadoxHunt hunt = PARADOXES.get(i);
            if (hunt.targetId.equals(player.getUUID()) && hunt.entity.level() == player.level()
                && ticks - hunt.lastAttackAt <= 40L) {
                hunt.kills++;
                if (hunt.kills >= 3) {
                    hunt.entity.discard();
                    PARADOXES.remove(i);
                    player.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §7Он забрал достаточно. Разлом закрывается."));
                }
                return;
            }
        }
    }

    private static void spawnAnomalyMannequin(ServerPlayer target, double forward, double side, long lifetime) {
        ServerLevel level = (ServerLevel)target.level();
        double yaw = Math.toRadians(target.getYRot());
        double x = target.getX() - Math.sin(yaw)*forward + Math.cos(yaw)*side;
        double z = target.getZ() + Math.cos(yaw)*forward + Math.sin(yaw)*side;
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(x, target.getY(), z));
        Mannequin phantom = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
        if (phantom == null) return;
        phantom.setPos(ground.getX()+0.5, ground.getY(), ground.getZ()+0.5);
        phantom.setComponent(DataComponents.PROFILE, ResolvableProfile.createUnresolved(target.getUUID()));
        phantom.setSilent(true);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack item = target.getItemBySlot(slot);
            if (!item.isEmpty()) phantom.setItemSlot(slot, item.copy());
        }
        level.addFreshEntity(phantom);
        OBSERVERS.add(new Observer(phantom, target, ticks + lifetime));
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
        PERMANENT_GLITCH_PLAYERS.remove(p.getUUID());
        p.removeEffect(GlitchEffects.GLITCH);
        p.sendSystemMessage(Component.literal("§a[GLITCH] БАГ сброшен."));
    }

    private static void applyGlitchEffect(ServerPlayer p) {
        // Keep an authoritative server-side infection flag; milk is countered on the next tick
        // and the flag is copied across death/respawn.
        PERMANENT_GLITCH_PLAYERS.add(p.getUUID());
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
            level.getGameTime() + 20L * 150L);
        PORTALS.add(portal);
        if (PARADOXES.isEmpty()) spawnParadox(portal, anchor);
        level.playSound(null, BlockPos.containing(portal.x(), portal.y(), portal.z()),
            net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
            net.minecraft.sounds.SoundSource.AMBIENT, 2.4F, 0.45F);
        for (ServerPlayer nearby : level.players()) {
            if (nearby.distanceToSqr(portal.x(), portal.y(), portal.z()) < 128.0 * 128.0) {
                nearby.sendSystemMessage(Component.literal("§5[GLITCH] §dСИЛЬНЫЙ РАЗРЫВ РЕАЛЬНОСТИ ОБНАРУЖЕН."));
            }
        }
    }

    private static void drawPortal(Portal portal) {
        ServerLevel level = portal.level();
        double x = portal.x(), y = portal.y() + 1.0, z = portal.z();
        long age = level.getGameTime();
        // Animated beacon column: visible at a distance and through most terrain silhouettes.
        for (int h = 0; h <= 28; h += 2) {
            double beamX = x + Math.sin(age * 0.045D + h * 0.12D) * 0.18D;
            double beamZ = z + Math.cos(age * 0.045D + h * 0.12D) * 0.18D;
            level.sendParticles(ParticleTypes.END_ROD, beamX, y + h, beamZ, 2, 0.12, 0.35, 0.12, 0.015);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, beamX, y + h, beamZ, 3, 0.22, 0.45, 0.22, 0.025);
        }
        // Large rotating oval frame with a bright, dense center.
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI * 2.0 / 48.0 + age * 0.012D;
            double jitter = (Math.random() - 0.5) * 0.16D;
            double px = x + Math.cos(a) * (1.55D + jitter);
            double py = y + 1.8D + Math.sin(a) * 2.2D;
            double pz = z + Math.sin(a) * 0.22D;
            level.sendParticles(BLACK, px, py, pz, 3, 0.035, 0.06, 0.035, 0.0);
            level.sendParticles(ParticleTypes.PORTAL, px, py, pz, 3, 0.10, 0.12, 0.10, 0.06);
            if (i % 3 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, px, py, pz, 2, 0.08, 0.12, 0.08, 0.025);
            }
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y + 1.8D, z, 32, 0.65, 1.0, 0.45, 0.08);
        level.sendParticles(ParticleTypes.PORTAL, x, y + 1.8D, z, 28, 0.8, 1.1, 0.5, 0.10);
        if (age % 40L == 0L) {
            level.playSound(null, BlockPos.containing(x, y, z),
                net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                net.minecraft.sounds.SoundSource.AMBIENT, 1.8F, 0.35F);
        }
    }

    private static BlockPos findNearestCommandBlock(ServerLevel level, BlockPos center) {
        BlockPos nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        // Search a wider area around spawn; only already-loaded chunks are inspected.
        int horizontal = 256;
        int vertical = 64;
        for (int x = center.getX() - horizontal; x <= center.getX() + horizontal; x++) {
            for (int z = center.getZ() - horizontal; z <= center.getZ() + horizontal; z++) {
                for (int y = Math.max(level.getMinY(), center.getY() - vertical);
                     y <= Math.min(level.getMaxY() - 1, center.getY() + vertical); y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.hasChunkAt(pos)) continue;
                    Block block = level.getBlockState(pos).getBlock();
                    if (block == Blocks.COMMAND_BLOCK || block == Blocks.REPEATING_COMMAND_BLOCK
                        || block == Blocks.CHAIN_COMMAND_BLOCK) {
                        double distance = pos.distSqr(center);
                        if (distance < nearestDistance) {
                            nearestDistance = distance;
                            nearest = pos.immutable();
                        }
                    }
                }
            }
        }
        return nearest;
    }

    private static void activateBetaEvent(MinecraftServer server, ServerLevel level, BlockPos center) {
        if (betaEventStarted) return;
        BlockPos nearest = findNearestCommandBlock(level, center);
        if (nearest == null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                player.sendSystemMessage(Component.literal("§8[???] §dКОМАНДНЫЙ УЗЕЛ НЕ НАЙДЕН."));
            }
            return;
        }

        net.minecraft.world.entity.LightningBolt lightning =
            EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (lightning != null) {
            lightning.setPos(nearest.getX() + 0.5D, nearest.getY(), nearest.getZ() + 0.5D);
            level.addFreshEntity(lightning);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
            nearest.getX() + 0.5D, nearest.getY() + 1.0D, nearest.getZ() + 0.5D,
            100, 1.1D, 1.0D, 1.1D, 0.12D);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL,
            nearest.getX() + 0.5D, nearest.getY() + 1.0D, nearest.getZ() + 0.5D,
            140, 1.4D, 1.2D, 1.4D, 0.08D);
        level.playSound(null, nearest, net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER,
            net.minecraft.sounds.SoundSource.WEATHER, 3.0F, 0.75F);
        level.setBlock(nearest, ERROR_BLOCK.defaultBlockState(), 3);
        // Keep the permanent Beta rift centered on the damaged command block.
        // PORTALS is rendered and handled by the normal portal tick loop.
        Portal permanentRift = new Portal(level, nearest.getX() + 0.5D, nearest.getY() + 1.0D,
            nearest.getZ() + 0.5D, Long.MAX_VALUE);
        PORTALS.add(permanentRift);
        // Let the world settle after the cinematic before the first hunt begins.
        // tickParadoxes will use this timestamp to release the first Paradox 90 seconds later.
        nextParadoxSpawnAt = ticks + 20L * 90L;
        betaEventStarted = true;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(Component.literal("§8[???] §dПОВЕРХНОСТЬ ПОВРЕЖДЕНА."));
        }
    }

    // Rebuild the permanent rift from its saved marker block whenever the server starts.
    // The block is part of the world save; the in-memory PORTALS list is not.
    private static void restorePermanentBetaRift(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        BlockPos spawn = overworld.getRespawnData().pos();
        BlockPos marker = findSavedRiftMarker(overworld, spawn);
        if (marker != null) {
            PORTALS.removeIf(portal -> portal.level() == overworld && portal.expiresAt() == Long.MAX_VALUE);
            PORTALS.add(new Portal(overworld, marker.getX() + 0.5D, marker.getY() + 1.0D,
                marker.getZ() + 0.5D, Long.MAX_VALUE));
            betaEventStarted = true;
        }
    }

    private static BlockPos findSavedRiftMarker(ServerLevel level, BlockPos center) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        int radius = 256;
        for (int x = center.getX() - radius; x <= center.getX() + radius; x++) {
            for (int z = center.getZ() - radius; z <= center.getZ() + radius; z++) {
                for (int y = Math.max(level.getMinY(), center.getY() - 64);
                     y <= Math.min(level.getMaxY() - 1, center.getY() + 64); y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.hasChunkAt(pos) || level.getBlockState(pos).getBlock() != ERROR_BLOCK) continue;
                    double distance = pos.distSqr(center);
                    if (distance < best) { best = distance; nearest = pos.immutable(); }
                }
            }
        }
        return nearest;
    }

    // A permanent return rift is anchored to Beta's own spawn and reconstructed every tick,
    // so it does not depend on the transient PORTALS list or particle state surviving a restart.
    // Beta ignores the normal-world unlock schedule: its anomalies can manifest before players
    // have discovered them in the main story. Each player gets an independent, shorter interval.
    private static void tickBetaAnomalies(MinecraftServer server) {
        if (ticks % 10L != 0L) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.level().dimension().equals(BETA)) {
                BETA_ANOMALY_NEXT.remove(player.getUUID());
                BETA_MEMORY.remove(player.getUUID());
                continue;
            }
            BetaMemory memory = BETA_MEMORY.computeIfAbsent(player.getUUID(), id -> {
                BetaMemory created = new BetaMemory();
                created.enteredAt = ticks;
                return created;
            });
            updateBetaMemory(player, memory);
            renderBetaZone(player, memory);
            applyBetaMutation(player);

            long elapsed = ticks - memory.enteredAt;
            // The longer the visit, the more often Beta attempts a personal manifestation.
            long interval = elapsed < 2400L ? 90L : elapsed < 6000L ? 60L : 35L;
            long next = BETA_ANOMALY_NEXT.computeIfAbsent(player.getUUID(), id -> ticks + 30L);
            if (ticks < next) continue;
            BETA_ANOMALY_NEXT.put(player.getUUID(), ticks + interval + (long)(Math.random() * 30.0D));
            double chance = elapsed < 2400L ? 0.82D : elapsed < 6000L ? 0.93D : 1.0D;
            if (Math.random() > chance) continue;

            // Beta ignores ordinary day unlocks; personal behaviour subtly changes event selection.
            ANOMALY_COOLDOWNS.put(player.getUUID(), ticks - 1L);
            double roll = Math.random();
            if (elapsed > 6000L && roll < 0.20D) {
                spawnEcho(player);
            } else if (memory.fear > memory.curiosity && roll < 0.48D) {
                betaFootstepEcho(player);
            } else if (memory.curiosity > memory.fear && roll < 0.48D) {
                betaMemoryEcho(player, memory);
            } else if (roll < 0.64D) {
                betaForeignSession(player);
            } else {
                int event = (int)(Math.random() * 8.0D);
                switch (event) {
                    case 0 -> lastLight(player);
                    case 1 -> observer(player);
                    case 2 -> wrongTime(player);
                    case 3 -> secondSilhouette(player);
                    case 4 -> repetition(player);
                    case 5 -> falseMessage(player);
                    case 6 -> corruptedEcho(player);
                    default -> blackSky(player);
                }
            }
        }
    }

    private static void updateBetaMemory(ServerPlayer player, BetaMemory memory) {
        double dx = player.getX() - memory.lastX;
        double dz = player.getZ() - memory.lastZ;
        if (memory.initialized) {
            double moved = Math.sqrt(dx * dx + dz * dz);
            memory.traveled += moved;
            memory.curiosity = Math.min(1000.0D, memory.curiosity + moved * (player.isSprinting() ? 1.4D : 1.0D));
        } else {
            memory.initialized = true;
        }
        memory.lastX = player.getX();
        memory.lastZ = player.getZ();
        if (player.isShiftKeyDown() || player.getHealth() < player.getMaxHealth() * 0.35F) {
            memory.fear = Math.min(1000.0D, memory.fear + 2.0D);
        } else {
            memory.fear = Math.max(0.0D, memory.fear - 0.35D);
        }

        int chunkX = player.blockPosition().getX() >> 4;
        int chunkZ = player.blockPosition().getZ() >> 4;
        long chunkKey = ((long) chunkX & 0xffffffffL) | (((long) chunkZ & 0xffffffffL) << 32);
        if (!memory.hasLastChunk || memory.lastChunkKey != chunkKey) {
            boolean revisited = !memory.visitedChunks.add(chunkKey);
            if (revisited) memory.revisitCount++;
            if (revisited && memory.echoedChunks.add(chunkKey) && !memory.nearbyBlocks.isEmpty()) {
                betaMemoryEcho(player, memory);
            }
            memory.lastChunkKey = chunkKey;
            memory.hasLastChunk = true;
        }

        // Keep a small, bounded sample of nearby solid blocks as a memory of the place.
        if (ticks - memory.lastSample >= 40L) {
            memory.lastSample = ticks;
            BlockPos origin = player.blockPosition();
            for (int i = 0; i < 28 && memory.nearbyBlocks.size() < 128; i++) {
                int ox = (int)(Math.random() * 9.0D) - 4;
                int oy = (int)(Math.random() * 5.0D) - 2;
                int oz = (int)(Math.random() * 9.0D) - 4;
                BlockPos pos = origin.offset(ox, oy, oz);
                BlockState state = player.level().getBlockState(pos);
                if (state.isAir() || !state.isSolid() || state.hasBlockEntity() || isNearPortal((ServerLevel) player.level(), pos, 9.0D)) continue;
                memory.nearbyBlocks.add(new MemoryBlock(ox, oy, oz, state));
            }
        }
        evaluateBetaMutation(player, memory);
    }

    private static final String MUTATION_OBSERVER = "glitch_mutation_observer";
    private static final String MUTATION_RESONATOR = "glitch_mutation_resonator";
    private static final String MUTATION_DISTORTED = "glitch_mutation_distorted";
    private static final String MUTATION_MEMORY = "glitch_mutation_memory";

    private static boolean hasBetaMutation(ServerPlayer player) {
        return GlitchStory.getMutation(player) != null;
    }

    // One permanent identity per player. Scoreboard tags are stored with player data,
    // so the mutation survives leaving Beta, death, and reconnecting.
    private static void evaluateBetaMutation(ServerPlayer player, BetaMemory memory) {
        if (hasBetaMutation(player)) return;
        long elapsed = ticks - memory.enteredAt;
        double observerScore = memory.traveled;
        double fearScore = memory.fear;
        double memoryScore = memory.revisitCount * 24.0D;
        double resonatorScore = elapsed / 18.0D;

        String selected = null;
        double best = 0.0D;
        if (memoryScore >= 120.0D && memoryScore > best) { selected = MUTATION_MEMORY; best = memoryScore; }
        if (fearScore >= 100.0D && fearScore > best) { selected = MUTATION_DISTORTED; best = fearScore; }
        if (observerScore >= 260.0D && observerScore > best) { selected = MUTATION_OBSERVER; best = observerScore; }
        if (elapsed >= 6000L && resonatorScore > best) { selected = MUTATION_RESONATOR; }

        if (selected == null) return;
        GlitchStory.setMutation(player, selected);
        String name = switch (selected) {
            case MUTATION_OBSERVER -> "НАБЛЮДАТЕЛЬ";
            case MUTATION_RESONATOR -> "РЕЗОНАТОР";
            case MUTATION_DISTORTED -> "ИСКАЖЁННЫЙ";
            default -> "НОСИТЕЛЬ ПАМЯТИ";
        };
        player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §fСИГНАТУРА БЕТЫ ЗАКРЕПЛЕНА"));
        player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §7Обнаружено устойчивое изменение: §d" + name + "§7. Ваше состояние изменилось."));
        ServerLevel level = (ServerLevel) player.level();
        double px = player.getX(), py = player.getY() + 0.15D, pz = player.getZ();
        for (int ring = 0; ring < 3; ring++) {
            double radius = 0.65D + ring * 0.48D;
            for (int point = 0; point < 18; point++) {
                double angle = point * Math.PI * 2.0D / 18.0D + ring * 0.22D;
                level.sendParticles(ring == 1 ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL,
                    px + Math.cos(angle) * radius, py + 0.12D * ring, pz + Math.sin(angle) * radius,
                    1, 0.015D, 0.025D, 0.015D, 0.0D);
            }
        }
        level.sendParticles(ParticleTypes.ENCHANT, px, py + 1.0D, pz, 48, 0.55D, 1.1D, 0.55D, 0.8D);
        level.sendParticles(ParticleTypes.SOUL, px, py + 1.0D, pz, 18, 0.35D, 0.9D, 0.35D, 0.035D);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, px, py + 0.8D, pz, 70, 0.9D, 1.0D, 0.9D, 0.08D);
        level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
            net.minecraft.sounds.SoundSource.AMBIENT, 0.95F, 0.48F);
        level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
            net.minecraft.sounds.SoundSource.AMBIENT, 0.65F, 0.82F);
    }

    // Mutations grant subtle, identity-specific effects only while their bearer is in Beta.
    private static void applyBetaMutation(ServerPlayer player) {
        if (ticks % 100L != 0L) return;
        ServerLevel level = (ServerLevel) player.level();
        if (MUTATION_OBSERVER.equals(GlitchStory.getMutation(player))) {
            level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.5D, player.getZ(),
                5, 0.45D, 0.5D, 0.45D, 0.01D);
            if (Math.random() < 0.35D) spawnAnomalyMannequin(player, 9.0D, 1.5D, 50L);
        } else if (MUTATION_RESONATOR.equals(GlitchStory.getMutation(player))) {
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 0.2D, player.getZ(),
                14, 0.65D, 0.15D, 0.65D, 0.025D);
            level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                net.minecraft.sounds.SoundSource.AMBIENT, 0.35F, 0.75F);
        } else if (MUTATION_DISTORTED.equals(GlitchStory.getMutation(player))) {
            level.sendParticles(ParticleTypes.ASH, player.getX(), player.getY() + 1.0D, player.getZ(),
                12, 0.7D, 0.8D, 0.7D, 0.005D);
            if (player.getHealth() < player.getMaxHealth() * 0.5F) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 30, 0, true, false, false));
            }
        } else if (MUTATION_MEMORY.equals(GlitchStory.getMutation(player))) {
            level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0D, player.getZ(),
                16, 0.9D, 0.8D, 0.9D, 0.02D);
            if (Math.random() < 0.2D) betaMemoryEcho(player, BETA_MEMORY.get(player.getUUID()));
        }
    }

    // Keep every active rift and its approach clear of generated memory fragments.
    private static boolean isNearPortal(ServerLevel level, BlockPos pos, double radius) {
        double radiusSqr = radius * radius;
        for (Portal portal : PORTALS) {
            if (portal.level() != level) continue;
            double dx = pos.getX() + 0.5D - portal.x();
            double dy = pos.getY() + 0.5D - portal.y();
            double dz = pos.getZ() + 0.5D - portal.z();
            if (dx * dx + dy * dy + dz * dz < radiusSqr) return true;
        }
        // The permanent exit in Beta is rendered at Beta's world spawn, outside PORTALS.
        if (level.dimension().equals(BETA)) {
            BlockPos spawn = level.getRespawnData().pos();
            BlockPos exit = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn);
            double dx = pos.getX() + 0.5D - (exit.getX() + 0.5D);
            double dy = pos.getY() + 0.5D - (exit.getY() + 1.0D);
            double dz = pos.getZ() + 0.5D - (exit.getZ() + 0.5D);
            if (dx * dx + dy * dy + dz * dz < radiusSqr) return true;
        }
        return false;
    }

    private static void betaMemoryEcho(ServerPlayer player, BetaMemory memory) {
        if (memory.nearbyBlocks.isEmpty()) return;
        ServerLevel level = (ServerLevel) player.level();
        double yaw = Math.toRadians(player.getYRot());
        int anchorX = (int)Math.floor(player.getX() - Math.sin(yaw) * 22.0D);
        int anchorZ = (int)Math.floor(player.getZ() + Math.cos(yaw) * 22.0D);
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            new BlockPos(anchorX, 0, anchorZ));
        if (isNearPortal(level, ground, 10.0D)) return;
        int placed = 0;
        for (MemoryBlock block : memory.nearbyBlocks) {
            if (placed >= 56) break;
            BlockPos target = ground.offset(block.x(), block.y(), block.z());
            if (!level.hasChunkAt(target) || !level.getBlockState(target).isAir()
                || isNearPortal(level, target, 9.0D)) continue;
            level.setBlock(target, block.state(), 3);
            placed++;
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, ground.getX() + 0.5D, ground.getY() + 1.0D,
            ground.getZ() + 0.5D, 28, 2.0D, 1.0D, 2.0D, 0.015D);
        level.playSound(null, ground, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
            net.minecraft.sounds.SoundSource.AMBIENT, 0.45F, 0.35F);
    }

    private static void renderBetaZone(ServerPlayer player, BetaMemory memory) {
        if (ticks % 10L != 0L) return;
        ServerLevel level = (ServerLevel) player.level();
        BlockPos spawn = level.getRespawnData().pos();
        double dx = player.getX() - spawn.getX();
        double dz = player.getZ() - spawn.getZ();
        double angle = Math.atan2(dz, dx);
        int zone = Math.floorMod((int)Math.floor((angle + Math.PI) / (Math.PI / 2.0D)), 4);
        net.minecraft.core.particles.ParticleOptions particles = switch (zone) {
            case 0 -> ParticleTypes.ASH;             // Dead Forest
            case 1 -> ParticleTypes.SNOWFLAKE;       // Null Zone
            case 2 -> ParticleTypes.REVERSE_PORTAL;  // Rift
            default -> ParticleTypes.SOUL;           // Archive
        };
        double radius = Math.sqrt(dx * dx + dz * dz);
        if (radius > 18.0D && radius < 176.0D) {
            level.sendParticles(particles, player.getX(), player.getY() + 1.0D, player.getZ(),
                5, 5.0D, 2.0D, 5.0D, zone == 2 ? 0.025D : 0.003D);
            if (ticks % 100L == 0L && Math.random() < 0.22D) {
                if (zone == 3) {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                        net.minecraft.sounds.SoundSource.AMBIENT, 0.25F, 0.45F);
                } else {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        net.minecraft.sounds.SoundEvents.WIND_CHARGE_BURST,
                        net.minecraft.sounds.SoundSource.AMBIENT, 0.25F, 0.45F);
                }
            }
        }
    }

    // Beta-only anomaly: delayed footsteps follow the player through the fog,
    // but no entity is ever present. The sound seems to come from just behind them.
    private static void betaFootstepEcho(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        double yaw = Math.toRadians(player.getYRot());
        double backX = player.getX() + Math.sin(yaw) * 2.2D;
        double backZ = player.getZ() - Math.cos(yaw) * 2.2D;
        BlockPos soundPos = BlockPos.containing(backX, player.getY(), backZ);
        level.playSound(null, soundPos, net.minecraft.sounds.SoundEvents.STONE_STEP,
            net.minecraft.sounds.SoundSource.AMBIENT, 0.9F, 0.62F);
        level.sendParticles(ParticleTypes.ASH, backX, player.getY() + 0.05D, backZ,
            7, 0.18D, 0.03D, 0.18D, 0.002D);
    }

    // Beta-only anomaly: a second copy appears close by, as if another player joined the world.
    private static void betaForeignSession(ServerPlayer player) {
        double side = Math.random() < 0.5D ? -2.5D : 2.5D;
        spawnAnomalyMannequin(player, 4.0D + Math.random() * 2.0D, side, 20L * 6L);
        ((ServerLevel) player.level()).playSound(null, player.blockPosition(),
            net.minecraft.sounds.SoundEvents.ENDERMAN_STARE,
            net.minecraft.sounds.SoundSource.AMBIENT, 0.55F, 0.45F);
        player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §7Обнаружена ещё одна активная сессия."));
    }

    private static void handleBetaExitPortal(MinecraftServer server) {
        ServerLevel beta = server.getLevel(BETA);
        if (beta == null) return;
        BlockPos spawn = beta.getRespawnData().pos();
        BlockPos surface = beta.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn);
        double x = surface.getX() + 0.5D;
        double y = surface.getY() + 1.0D;
        double z = surface.getZ() + 0.5D;
        // Particle portals are expensive: render every fourth server tick, not every tick.
        if (ticks % 4L == 0L) {
            drawPortal(new Portal(beta, x, y, z, Long.MAX_VALUE));
        }
        // Teleporting removes a player from beta.players(); iterate over a stable snapshot.
        for (ServerPlayer player : List.copyOf(beta.players())) {
            // The rift is Beta's boundary anchor: players cannot wander indefinitely far away.
            if (player.distanceToSqr(x, y, z) > 192.0D * 192.0D) {
                BlockPos returnNear = findSafeSurface(beta, surface.getX() + 10, surface.getZ() + 10);
                player.teleportTo(beta, returnNear.getX() + 0.5D, returnNear.getY(),
                    returnNear.getZ() + 0.5D, Set.of(), player.getYRot(), player.getXRot(), false);
                player.sendSystemMessage(Component.literal("§8[???] §7Ты ушёл слишком далеко."));
                continue;
            }
            if (player.distanceToSqr(x, y, z) < 2.8D * 2.8D) {
                BETA_RETURNS.remove(player.getUUID());
                ServerLevel overworld = server.overworld();
                BlockPos worldSpawn = overworld.getRespawnData().pos();
                BlockPos safeSpawn = findSafeSurface(overworld, worldSpawn.getX(), worldSpawn.getZ());
                player.teleportTo(overworld, safeSpawn.getX() + 0.5D, safeSpawn.getY(),
                    safeSpawn.getZ() + 0.5D, Set.of(), overworld.getRespawnData().yaw(), 0.0F, false);
                player.sendSystemMessage(Component.literal("§8[СИСТЕМА] Вы вернулись в обычный мир."));
            }
        }
    }

    // Fusion is a sustained world event, not merely a portal spawn.
    private static void tickMergeEnding(MinecraftServer server) {
        if (!mergeEndingStarted || mergeLevel == null || mergeStartedAt < 0L) return;
        long elapsed = ticks - mergeStartedAt;
        ServerLevel level = mergeLevel;
        if (elapsed < 2400L && ticks - mergeLastRiftAt >= Math.max(35L, 100L - elapsed / 32L)) {
            mergeLastRiftAt = ticks;
            double angle = Math.random() * Math.PI * 2.0D;
            double radius = 7.0D + Math.random() * 30.0D;
            double px = mergeX + Math.cos(angle) * radius;
            double pz = mergeZ + Math.sin(angle) * radius;
            BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BlockPos.containing(px, mergeY, pz));
            PORTALS.add(new Portal(level, px, ground.getY() + 1.0D, pz, level.getGameTime() + 3000L));
        }
        if (elapsed >= 2400L) {
            for (int i = 0; i < PORTALS.size(); i++) {
                Portal portal = PORTALS.get(i);
                if (portal.level() == level) PORTALS.set(i,
                    new Portal(level, portal.x(), portal.y(), portal.z(), Long.MAX_VALUE));
            }
        }
        if (ticks % 3L == 0L) {
            double eyeY = mergeY + 34.0D;
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI * 2.0D / 40.0D;
                level.sendParticles(ParticleTypes.END_ROD, mergeX + Math.cos(a) * 7.0D,
                    eyeY + Math.sin(a) * 1.5D, mergeZ + Math.sin(a) * 1.8D,
                    2, 0.08D, 0.08D, 0.08D, 0.0D);
            }
            level.sendParticles(BLACK, mergeX, eyeY, mergeZ, 24, 0.45D, 0.18D, 0.35D, 0.0D);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mergeX, eyeY, mergeZ,
                10, 0.18D, 0.12D, 0.18D, 0.0D);
        }
        if (ticks % 5L == 0L) {
            for (int arm = 0; arm < 4; arm++) {
                double angle = arm * Math.PI / 2.0D;
                double tx = mergeX + Math.cos(angle) * 5.0D;
                double tz = mergeZ + Math.sin(angle) * 5.0D;
                for (int step = 0; step <= 18; step++) {
                    double t = step / 18.0D;
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        mergeX + (tx - mergeX) * t, mergeY + 2.0D + t * 31.0D,
                        mergeZ + (tz - mergeZ) * t, 3, 0.12D, 0.12D, 0.12D, 0.01D);
                }
                for (int cross = -2; cross <= 2; cross++) {
                    level.sendParticles(ParticleTypes.END_ROD, tx + cross * 0.55D,
                        mergeY + 2.0D, tz, 3, 0.08D, 0.08D, 0.08D, 0.0D);
                }
            }
        }
        for (ServerPlayer player : List.copyOf(level.players())) {
            double dx = mergeX - player.getX(), dz = mergeZ - player.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > 42.0D) continue;
            if (ticks % 20L == 0L) {
                level.sendParticles(ParticleTypes.ASH, player.getX(), player.getY() + 1.0D,
                    player.getZ(), 42, 7.0D, 3.0D, 7.0D, 0.004D);
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1.0D,
                    player.getZ(), 18, 3.0D, 2.0D, 3.0D, 0.025D);
            }
            if (ticks % 40L == 0L) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0, true, false, false));
                if (distance < 24.0D)
                    player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 25, 0, true, false, false));
            }
            if (distance > 2.5D && distance < 34.0D) {
                double strength = (1.0D - distance / 42.0D) * 0.055D;
                player.push(dx / Math.max(distance, 0.01D) * strength, 0.012D,
                    dz / Math.max(distance, 0.01D) * strength);
            }
        }
        if (ticks % 100L == 0L)
            level.playSound(null, BlockPos.containing(mergeX, mergeY, mergeZ),
                net.minecraft.sounds.SoundEvents.WITHER_AMBIENT,
                net.minecraft.sounds.SoundSource.AMBIENT, 2.4F, 0.35F);
    }

    private static void handlePermanentBetaPortals(MinecraftServer server) {
        Set<Long> rendered = new java.util.HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level().dimension().equals(BETA)) continue;
            ServerLevel level = (ServerLevel) player.level();
            BlockPos origin = player.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-4, -4, -4), origin.offset(4, 4, 4))) {
                Block block = level.getBlockState(pos).getBlock();
                if (block != GLITCH_BLOCK && block != ERROR_BLOCK) continue;
                long key = pos.asLong();
                Portal saved = new Portal(level, pos.getX() + 0.5D, pos.getY() + 1.0D,
                    pos.getZ() + 0.5D, Long.MAX_VALUE);
                if (rendered.add(key)) {
                    boolean known = PORTALS.stream().anyMatch(portal -> portal.level() == level
                        && portal.expiresAt() == Long.MAX_VALUE
                        && Math.abs(portal.x() - saved.x()) < 0.1D
                        && Math.abs(portal.z() - saved.z()) < 0.1D);
                    if (!known) PORTALS.add(saved);
                    drawPortal(saved);
                }
                if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.8D, pos.getZ() + 0.5D) < 2.8D * 2.8D) {
                    teleportBeta(player);
                    break;
                }
            }
        }
    }

    private static void teleportBeta(ServerPlayer p) {
        ServerLevel beta = p.level().getServer().getLevel(BETA);
        if (beta == null) return;
        // No automatic one-minute return: players leave Beta through its visible exit rift.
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
