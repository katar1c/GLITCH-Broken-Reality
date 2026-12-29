package dev.glitch;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent 150-real-day campaign for GLITCH: Broken Reality.
 *
 * The campaign clock is stored in the save directory and uses wall-clock time,
 * so server restarts and offline time do not reset or pause the story.
 */
public final class GlitchStory implements ModInitializer {
    private static final long DAY_MS = 86_400_000L;
    private static final long CAMPAIGN_MS = 150L * DAY_MS;
    private static final long SAVE_INTERVAL_MS = 60_000L;
    private static final long NORMAL_BEAT_GAP_MS = 5L * 60_000L;
    private static final long CATCH_UP_GAP_MS = 20_000L;
    private static final ResourceKey<Level> BETA = ResourceKey.create(
        Registries.DIMENSION, Identifier.fromNamespaceAndPath("glitch", "beta"));

    private static final String MUTATION_OBSERVER = "glitch_mutation_observer";
    private static final String MUTATION_RESONATOR = "glitch_mutation_resonator";
    private static final String MUTATION_DISTORTED = "glitch_mutation_distorted";
    private static final String MUTATION_MEMORY = "glitch_mutation_memory";

    private record Beat(int day, String sender, String text, boolean personal) {}
    private record ChoiceHold(String choice, long startedAt) {}

    private static final List<Beat> BEATS = List.of(
        new Beat(1, "[СИГНАЛ / 01]", "…приём… приём…", false),
        new Beat(3, "[СИСТЕМА]", "Нестабильность обнаружена. Источник сигнала не определён.", false),
        new Beat(7, "[НЕИЗВЕСТНЫЙ]", "Если вы слышите меня — не ищите источник сигнала.", false),
        new Beat(10, "[СИСТЕМА]", "Обнаружен узел. Его состояние не соответствует сохранённым данным.", false),
        new Beat(14, "[СИСТЕМА]", "Временная метка не совпадает.", false),
        new Beat(18, "[НЕИЗВЕСТНЫЙ]", "Не открывайте разлом. Он не ведёт туда, куда вы думаете.", false),
        new Beat(22, "[СИСТЕМА]", "Изолированное пространство зарегистрировано: glitch:beta.", false),
        new Beat(26, "[НЕИЗВЕСТНЫЙ]", "Если услышите шаги за спиной — не пытайтесь догнать их.", false),
        new Beat(30, "[СИСТЕМА]", "Архив содержит фрагменты объектов, отсутствующих в текущем мире.", false),
        new Beat(35, "[СИСТЕМА]", "Обнаружена ещё одна активная сессия.", false),
        new Beat(40, "", "", true),
        new Beat(45, "[НЕИЗВЕСТНЫЙ]", "Это не копии. Это остатки тех, кого мир уже забыл.", false),
        new Beat(50, "[НЕИЗВЕСТНЫЙ]", "В Архиве есть комнаты, которых ещё никто не строил.", false),
        new Beat(55, "[НЕИЗВЕСТНЫЙ]", "Я помню этот мир. Но он был другим.", false),
        new Beat(60, "[СИСТЕМА]", "Не доверяйте сообщениям неизвестного источника.", false),
        new Beat(65, "[НЕИЗВЕСТНЫЙ]", "Вы не первые, кто сюда попал. Просто предыдущих больше не помнят.", false),
        new Beat(70, "", "", true),
        new Beat(75, "[СИСТЕМА]", "Обнаружено дублирование пользовательской сущности.", false),
        new Beat(80, "[НЕИЗВЕСТНЫЙ]", "Лес меняется, когда вы перестаёте на него смотреть.", false),
        new Beat(85, "[СИСТЕМА]", "Найдены структуры без зарегистрированного владельца.", false),
        new Beat(90, "[НЕИЗВЕСТНЫЙ]", "Когда-то я отвечал за этот мир. До того, как он начал исправлять меня.", false),
        new Beat(95, "", "", true),
        new Beat(100, "[СИСТЕМА]", "Нарушение локализации. Повреждение распространяется за пределы изоляции.", false),
        new Beat(105, "[СИСТЕМА]", "Запущен протокол карантина. Не покидайте безопасную область.", false),
        new Beat(110, "[НЕИЗВЕСТНЫЙ]", "Бета — не другое измерение. Это место, куда она складывает то, что хочет забыть.", false),
        new Beat(115, "[НЕИЗВЕСТНЫЙ]", "Скоро вам придётся выбрать. Не позволяйте ей сделать это за вас.", false),
        new Beat(120, "[СИСТЕМА]", "Первоначальный протокол предусматривал удаление нестабильных сущностей.", false),
        new Beat(125, "[СИСТЕМА]", "Подготовка последнего протокола. До завершения осталось 25 дней.", false),
        new Beat(130, "[НЕИЗВЕСТНЫЙ]", "Дверь открывается с обеих сторон. Теперь это понимает и она.", false),
        new Beat(135, "[СИСТЕМА]", "Критическое состояние. Очистка изолированного пространства неизбежна.", false),
        new Beat(140, "[НЕИЗВЕСТНЫЙ]", "Я не прошу верить мне. Я прошу не отдавать ей право решать за вас.", false),
        new Beat(145, "[СИСТЕМА]", "Доступны два финальных протокола. Выбор будет сохранён для всего мира.", false),
        new Beat(149, "[НЕИЗВЕСТНЫЙ]", "Завтра она попытается стереть всё. Если хотите изменить исход — решайте сейчас.", false)
    );

    private static MinecraftServer activeServer;
    private static Path saveFile;
    private static long startEpochMs;
    private static long nextBeatAtMs;
    private static long lastSaveAtMs;
    private static long serverTicks;
    private static int nextBeatIndex;
    private static boolean choiceIntroSent;
    private static String ending = "";
    private static boolean entrySceneUnlocked = false;
    private static final Map<UUID, String> VOTES = new HashMap<>();
    private static final Map<UUID, String> MUTATIONS = new HashMap<>();
    private static final Map<UUID, String> POWERS = new HashMap<>();
    private static final Map<UUID, ChoiceHold> CHOICE_HOLDS = new HashMap<>();
    private static final Set<UUID> ENDING_SEEN = new HashSet<>();

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(GlitchStory::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            saveState();
            activeServer = null;
            CHOICE_HOLDS.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(GlitchStory::tick);
    }

    private static void onServerStarted(MinecraftServer server) {
        activeServer = server;
        saveFile = server.getWorldPath(LevelResource.ROOT).resolve("glitch_story.properties");
        loadState();
        long now = System.currentTimeMillis();
        if (startEpochMs <= 0L) {
            startEpochMs = now;
            nextBeatAtMs = now;
            nextBeatIndex = 0;
            saveState();
        }
        if (nextBeatAtMs <= 0L) nextBeatAtMs = now;
        lastSaveAtMs = now;
    }

    private static void loadState() {
        VOTES.clear();
        MUTATIONS.clear();
        POWERS.clear();
        ENDING_SEEN.clear();
        nextBeatIndex = 0;
        choiceIntroSent = false;
        ending = "";
        entrySceneUnlocked = false;
        startEpochMs = 0L;
        nextBeatAtMs = 0L;
        if (saveFile == null || !Files.exists(saveFile)) return;

        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(saveFile, StandardCharsets.UTF_8)) {
            properties.load(reader);
            startEpochMs = parseLong(properties.getProperty("start_epoch_ms"), 0L);
            nextBeatAtMs = parseLong(properties.getProperty("next_beat_at_ms"), startEpochMs);
            nextBeatIndex = Math.max(0, Math.min(BEATS.size(),
                (int)parseLong(properties.getProperty("next_beat_index"), 0L)));
            choiceIntroSent = Boolean.parseBoolean(properties.getProperty("choice_intro_sent", "false"));
            ending = properties.getProperty("ending", "");
            entrySceneUnlocked = Boolean.parseBoolean(properties.getProperty("entry_scene_unlocked", "false"));
            for (String key : properties.stringPropertyNames()) {
                if (key.startsWith("vote.")) {
                    try {
                        String choice = properties.getProperty(key, "");
                        if (choice.equals("fusion") || choice.equals("unknown")) {
                            VOTES.put(UUID.fromString(key.substring(5)), choice);
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Ignore a malformed player entry without losing the campaign.
                    }
                } else if (key.startsWith("mutation.")) {
                    try {
                        String mutation = properties.getProperty(key, "");
                        if (mutation.equals("glitch_mutation_observer") || mutation.equals("glitch_mutation_resonator") || mutation.equals("glitch_mutation_distorted") || mutation.equals("glitch_mutation_memory")) {
                            MUTATIONS.put(UUID.fromString(key.substring("mutation.".length())), mutation);
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Ignore a malformed mutation entry.
                    }
                } else if (key.startsWith("power.")) {
                    try {
                        String power = properties.getProperty(key, "");
                        if (power.equals("time") || power.equals("space") || power.equals("illusion") || power.equals("shield") || power.equals("black_lightning") || power.equals("void_pulse") || power.equals("broken_gravity") || power.equals("last_chance") || power.equals("blood_rift") || power.equals("spectral_spear") || power.equals("watching_eye") || power.equals("green_protocol") || power.equals("zero_second") || power.equals("spectral_chains")) {
                            POWERS.put(UUID.fromString(key.substring("power.".length())), power);
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Ignore a malformed power entry.
                    }
                } else if (key.startsWith("ending_seen.")) {
                    try {
                        if (Boolean.parseBoolean(properties.getProperty(key))) {
                            ENDING_SEEN.add(UUID.fromString(key.substring("ending_seen.".length())));
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Ignore a malformed player entry.
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // A damaged story-state file starts a fresh campaign rather than crashing the server.
            startEpochMs = 0L;
            nextBeatIndex = 0;
            ending = "";
            VOTES.clear();
            ENDING_SEEN.clear();
        }
    }

    private static long parseLong(String value, long fallback) {
        try {
            return value == null ? fallback : Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static void saveState() {
        if (saveFile == null || startEpochMs <= 0L) return;
        Properties properties = new Properties();
        properties.setProperty("start_epoch_ms", Long.toString(startEpochMs));
        properties.setProperty("next_beat_at_ms", Long.toString(nextBeatAtMs));
        properties.setProperty("next_beat_index", Integer.toString(nextBeatIndex));
        properties.setProperty("choice_intro_sent", Boolean.toString(choiceIntroSent));
        properties.setProperty("ending", ending);
        properties.setProperty("entry_scene_unlocked", Boolean.toString(entrySceneUnlocked));
        VOTES.forEach((uuid, choice) -> properties.setProperty("vote." + uuid, choice));
        MUTATIONS.forEach((uuid, mutation) -> properties.setProperty("mutation." + uuid, mutation));
        POWERS.forEach((uuid, power) -> properties.setProperty("power." + uuid, power));
        ENDING_SEEN.forEach(uuid -> properties.setProperty("ending_seen." + uuid, "true"));

        Path temporary = saveFile.resolveSibling(saveFile.getFileName() + ".tmp");
        try {
            Files.createDirectories(saveFile.getParent());
            try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, "GLITCH: Broken Reality - persistent 150-day story");
            }
            try {
                Files.move(temporary, saveFile, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, saveFile, StandardCopyOption.REPLACE_EXISTING);
            }
            lastSaveAtMs = System.currentTimeMillis();
        } catch (IOException ignored) {
            // The next periodic save retries; story state remains in memory.
        }
    }

    private static void tick(MinecraftServer server) {
        if (activeServer != server || startEpochMs <= 0L) return;
        serverTicks++;
        long now = System.currentTimeMillis();
        long elapsed = Math.max(0L, now - startEpochMs);
        int day = (int)Math.min(150L, elapsed / DAY_MS + 1L);

        List<ServerPlayer> online = server.getPlayerList().getPlayers();
        if (ending.isEmpty() && nextBeatIndex < BEATS.size() && !online.isEmpty()) {
            Beat beat = BEATS.get(nextBeatIndex);
            if (day >= beat.day() && now >= nextBeatAtMs) {
                deliverBeat(server, beat);
                nextBeatIndex++;
                boolean catchingUp = nextBeatIndex < BEATS.size()
                    && BEATS.get(nextBeatIndex).day() < day;
                nextBeatAtMs = now + (catchingUp ? CATCH_UP_GAP_MS : NORMAL_BEAT_GAP_MS);
                saveState();
            }
        }

        if (day >= 145 && ending.isEmpty()) {
            if (!choiceIntroSent && !online.isEmpty()) {
                broadcast(server, "[СИСТЕМА]", "ДВА ФИНАЛЬНЫХ ПРОТОКОЛА ДОСТУПНЫ В БЕТЕ. Выбор останется за вами.");
                broadcast(server, "[НЕИЗВЕСТНЫЙ]", "Найдите два сигнала возле точки возвращения. Останьтесь у одного из них, чтобы сделать выбор.");
                choiceIntroSent = true;
                saveState();
            }
            updateChoiceShrines(server);
        }

        if (elapsed >= CAMPAIGN_MS && ending.isEmpty()) {
            finishCampaign(server);
        }

        if (!ending.isEmpty()) deliverEndingToLateJoiners(server);

        if (now - lastSaveAtMs >= SAVE_INTERVAL_MS) saveState();
    }

    private static void deliverBeat(MinecraftServer server, Beat beat) {
        if (beat.personal()) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                deliverPersonalBeat(player, beat.day());
            }
        } else {
            broadcast(server, beat.sender(), beat.text());
            playBeatEffect(server, beat.day());
        }
    }

    private static void deliverPersonalBeat(ServerPlayer player, int day) {
        String mutation = mutationName(player);
        String sender;
        String text;
        if (day == 40) {
            sender = "[СИСТЕМА]";
            text = mutation == null
                ? "Сканирование завершено. Изменение ещё не закрепилось."
                : "Обнаружено устойчивое изменение: " + mutation + ". Оно останется с вами.";
        } else if (day == 70) {
            sender = "[НЕИЗВЕСТНЫЙ]";
            if (MUTATION_MEMORY.equals(getMutation(player))) {
                text = "Ты возвращаешься туда, где уже был. Бета замечает, что ты помнишь.";
            } else if (MUTATION_OBSERVER.equals(getMutation(player))) {
                text = "Ты слишком долго смотришь в темноту. Теперь темнота смотрит в ответ.";
            } else if (MUTATION_RESONATOR.equals(getMutation(player))) {
                text = "Ты слышишь её сигналы. Не отвечай, даже если голос будет похож на мой.";
            } else if (MUTATION_DISTORTED.equals(getMutation(player))) {
                text = "Она оставила на тебе след. Не позволяй ей убедить тебя, что это спасение.";
            } else {
                text = "Она изучает каждого по-разному. Не думай, что отсутствие следа означает безопасность.";
            }
        } else {
            sender = "[СИСТЕМА]";
            text = mutation == null
                ? "Пользователь не классифицирован. Наблюдение продолжается."
                : "Профиль пользователя подтверждён: " + mutation + ". Поведение сохранено.";
        }
        player.sendSystemMessage(Component.literal("§8" + sender + " §7" + text));
    }

    public static int getCampaignDay() {
        if (startEpochMs <= 0L) return 1;
        return (int)Math.min(150L, Math.max(1L, (System.currentTimeMillis() - startEpochMs) / DAY_MS + 1L));
    }

    public static String getMutation(ServerPlayer player) {
        return MUTATIONS.get(player.getUUID());
    }

    public static void setMutation(ServerPlayer player, String mutation) {
        if (mutation == null) MUTATIONS.remove(player.getUUID());
        else MUTATIONS.put(player.getUUID(), mutation);
        saveState();
    }

    /** Returns the player's permanent magical contract, or null before awakening. */
    /** True only after the world intro cutscene has completed at least once. */
    public static boolean isEntrySceneUnlocked() {
        return entrySceneUnlocked;
    }

    /** Persistently unlock the arrival scene for all future joins. */
    public static void unlockEntryScene() {
        if (entrySceneUnlocked) return;
        entrySceneUnlocked = true;
        saveState();
    }

    public static String getPower(ServerPlayer player) {
        return POWERS.get(player.getUUID());
    }

    /** A contract is write-once: an existing power can never be rerolled. */
    public static boolean assignPower(ServerPlayer player, String power) {
        if (power == null || !(power.equals("time") || power.equals("space")
            || power.equals("illusion") || power.equals("shield") || power.equals("black_lightning")
            || power.equals("void_pulse") || power.equals("broken_gravity") || power.equals("last_chance") || power.equals("blood_rift") || power.equals("spectral_spear") || power.equals("watching_eye") || power.equals("green_protocol") || power.equals("zero_second") || power.equals("spectral_chains"))) return false;
        if (POWERS.containsKey(player.getUUID())) return false;
        POWERS.put(player.getUUID(), power);
        saveState();
        return true;
    }

    private static String mutationName(ServerPlayer player) {
        if (MUTATION_OBSERVER.equals(getMutation(player))) return "НАБЛЮДАТЕЛЬ";
        if (MUTATION_RESONATOR.equals(getMutation(player))) return "РЕЗОНАТОР";
        if (MUTATION_DISTORTED.equals(getMutation(player))) return "ИСКАЖЁННЫЙ";
        if (MUTATION_MEMORY.equals(getMutation(player))) return "НОСИТЕЛЬ ПАМЯТИ";
        return null;
    }

    private static void broadcast(MinecraftServer server, String sender, String text) {
        Component message = Component.literal("§8" + sender + " §7" + text);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(message);
        }
    }

    private static void playBeatEffect(MinecraftServer server, int day) {
        if (day != 18 && day != 35 && day != 75 && day != 100 && day != 130 && day != 145) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player.level() instanceof ServerLevel level)) continue;
            int count = day >= 100 ? 48 : 24;
            level.sendParticles(day == 35 || day == 75 ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL,
                player.getX(), player.getY() + 1.0D, player.getZ(), count,
                1.2D, 1.0D, 1.2D, 0.035D);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.AMBIENT, day >= 100 ? 0.9F : 0.45F, day >= 100 ? 0.4F : 0.65F);
        }
    }

    private static void updateChoiceShrines(MinecraftServer server) {
        ServerLevel beta = server.getLevel(BETA);
        if (beta == null) return;
        if (serverTicks % 20L == 0L) renderChoiceShrines(beta);
        for (ServerPlayer player : List.copyOf(beta.players())) {
            String choice = null;
            BlockPos fusion = choicePosition(beta, true);
            BlockPos unknown = choicePosition(beta, false);
            if (player.distanceToSqr(fusion.getX() + 0.5D, fusion.getY(), fusion.getZ() + 0.5D) <= 3.2D * 3.2D) {
                choice = "fusion";
            } else if (player.distanceToSqr(unknown.getX() + 0.5D, unknown.getY(), unknown.getZ() + 0.5D) <= 3.2D * 3.2D) {
                choice = "unknown";
            }

            if (choice == null) {
                CHOICE_HOLDS.remove(player.getUUID());
                continue;
            }
            ChoiceHold hold = CHOICE_HOLDS.get(player.getUUID());
            if (hold == null || !hold.choice().equals(choice)) {
                CHOICE_HOLDS.put(player.getUUID(), new ChoiceHold(choice, serverTicks));
                player.sendSystemMessage(Component.literal(choice.equals("fusion")
                    ? "§8[СИСТЕМА] §7Останьтесь здесь, чтобы подтвердить протокол Слияния."
                    : "§8[НЕИЗВЕСТНЫЙ] §7Останься здесь, если хочешь освободить меня."));
                continue;
            }
            if (serverTicks - hold.startedAt() < 100L) continue;
            String previous = VOTES.put(player.getUUID(), choice);
            CHOICE_HOLDS.remove(player.getUUID());
            if (!choice.equals(previous)) {
                player.sendSystemMessage(Component.literal(choice.equals("fusion")
                    ? "§8[СИСТЕМА] §fВыбор сохранён: СЛИЯНИЕ."
                    : "§8[НЕИЗВЕСТНЫЙ] §fВыбор сохранён: ОСВОБОЖДЕНИЕ."));
                beta.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.AMBIENT, 0.9F, choice.equals("fusion") ? 1.1F : 0.55F);
                saveState();
            }
        }
    }

    private static BlockPos choicePosition(ServerLevel beta, boolean fusion) {
        BlockPos spawn = beta.getRespawnData().pos();
        int x = spawn.getX() + (fusion ? -18 : 18);
        BlockPos surface = beta.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            new BlockPos(x, 0, spawn.getZ()));
        return surface.above();
    }

    private static void renderChoiceShrines(ServerLevel beta) {
        BlockPos fusion = choicePosition(beta, true);
        BlockPos unknown = choicePosition(beta, false);
        drawShrine(beta, fusion, true);
        drawShrine(beta, unknown, false);
    }

    private static void drawShrine(ServerLevel level, BlockPos center, boolean fusion) {
        double y = center.getY() + 0.12D;
        for (int i = 0; i < 24; i++) {
            double angle = i * Math.PI * 2.0D / 24.0D;
            double radius = 2.25D;
            double x = center.getX() + 0.5D + Math.cos(angle) * radius;
            double z = center.getZ() + 0.5D + Math.sin(angle) * radius;
            level.sendParticles(fusion ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL,
                x, y + Math.sin(angle * 2.0D) * 0.15D, z, 2, 0.025D, 0.08D, 0.025D, 0.005D);
        }
        level.sendParticles(fusion ? ParticleTypes.ENCHANT : ParticleTypes.ASH,
            center.getX() + 0.5D, center.getY() + 1.0D, center.getZ() + 0.5D,
            5, 0.55D, 0.45D, 0.55D, fusion ? 0.08D : 0.003D);
    }

    private static void finishCampaign(MinecraftServer server) {
        int fusionVotes = 0;
        int unknownVotes = 0;
        for (String vote : VOTES.values()) {
            if (vote.equals("fusion")) fusionVotes++;
            else if (vote.equals("unknown")) unknownVotes++;
        }
        if (fusionVotes == unknownVotes) {
            int mergeAffinity = 0;
            int unknownAffinity = 0;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (MUTATION_MEMORY.equals(getMutation(player)) || MUTATION_RESONATOR.equals(getMutation(player))) {
                    mergeAffinity++;
                }
                if (MUTATION_OBSERVER.equals(getMutation(player)) || MUTATION_DISTORTED.equals(getMutation(player))) {
                    unknownAffinity++;
                }
            }
            ending = mergeAffinity > unknownAffinity ? "fusion" : "unknown";
        } else {
            ending = fusionVotes > unknownVotes ? "fusion" : "unknown";
        }

        if (ending.equals("fusion")) {
            BrokenReality.beginFusionEnding(server);
            broadcast(server, "[СИСТЕМА]", "ПРОТОКОЛ СЛИЯНИЯ ПРИНЯТ. Граница между мирами больше не существует.");
            broadcast(server, "[НЕИЗВЕСТНЫЙ]", "Ты не закрыл дверь. Ты сделал так, чтобы она больше не была дверью.");
        } else {
            broadcast(server, "[НЕИЗВЕСТНЫЙ]", "Я свободен. Впервые за всё это время я могу вспомнить.");
            broadcast(server, "[СИСТЕМА]", "КРИТИЧЕСКАЯ ОШИБКА. ОПЕРАТОРСКИЙ КОНТРОЛЬ ПОТЕРЯН.");
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level() instanceof ServerLevel level) {
                level.sendParticles(ending.equals("fusion") ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL,
                    player.getX(), player.getY() + 1.0D, player.getZ(), 100,
                    2.0D, 1.5D, 2.0D, ending.equals("fusion") ? 0.08D : 0.045D);
                level.playSound(null, player.blockPosition(), ending.equals("fusion")
                    ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.WITHER_SPAWN,
                    SoundSource.AMBIENT, 1.4F, ending.equals("fusion") ? 0.7F : 0.45F);
                ENDING_SEEN.add(player.getUUID());
            }
        }
        saveState();
    }

    private static void deliverEndingToLateJoiners(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!ENDING_SEEN.add(player.getUUID())) continue;
            if (ending.equals("fusion")) {
                player.sendSystemMessage(Component.literal("§8[СИСТЕМА] §fМиры объединены. Сохраните то, что осталось."));
            } else {
                player.sendSystemMessage(Component.literal("§8[НЕИЗВЕСТНЫЙ] §fЯ помню тебя. Теперь я свободен."));
            }
            saveState();
        }
    }
}
