package dev.glitch;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.Random;
import java.util.ArrayDeque;
import java.util.Deque;

public final class GlitchClient implements ClientModInitializer {
    private static final Random RANDOM = new Random();
    private static final KeyMapping.Category KEY_CATEGORY =
        KeyMapping.Category.register(Identifier.fromNamespaceAndPath("glitch", "controls"));
    private static KeyMapping USE_SOUL_GEM_KEY;
    private static boolean soulPowerUnlocked;
    private static String soulPower = "";
    private static long blackSkyStartedAt;
    private static long blackSkyDurationMs;
    private static long nextShuffle;
    private static int frame;
    private static long darkenUntil;
    private static int darkenAlpha;
    private static Band[] bands = new Band[0];
    private static Block[] blocks = new Block[0];
    private static final Deque<LoreMessage> LORE_QUEUE = new ArrayDeque<>();
    private static final Deque<VoiceLine> VOICE_QUEUE = new ArrayDeque<>();
    private static long nextVoiceAt;
    private record VoiceLine(net.minecraft.sounds.SoundEvent sound, long durationMs) {}
    private static LoreMessage activeLore;
    private static long loreStartedAt;
    private static final long LORE_HOLD_MS = 2600L;
    private static final long LORE_FADE_MS = 350L;
    private record LoreMessage(String sender, String text, boolean system) {}

    private record Band(int y, int height, int offset, int color, int alpha) {}
    private record Block(int x, int y, int width, int height, int color) {}

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(SoulGemPayloads.Power.TYPE, (payload, context) -> {
            soulPower = payload.id();
            soulPowerUnlocked = true;
        });
        ClientPlayNetworking.registerGlobalReceiver(SoulGemPayloads.BlackSky.TYPE, (payload, context) -> {
            blackSkyStartedAt = System.currentTimeMillis();
            blackSkyDurationMs = payload.seconds() * 1000L;
            skyVoids = new SkyVoid[0];
            context.client().getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.RAID_HORN.value(), 1.0F, 0.65F));
        });
        USE_SOUL_GEM_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.glitch.use_soul_gem",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_R,
            KEY_CATEGORY
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (USE_SOUL_GEM_KEY.consumeClick()) {
                if (client.player == null || client.gameMode == null) continue;
                if (soulPowerUnlocked) ClientPlayNetworking.send(new SoulGemPayloads.Use());
            }
        });
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            String raw = message.getString().replaceAll("§[0-9A-FK-ORa-fk-or]", "");
            String sender = loreSender(raw);
            if (sender == null) return true;

            String body = raw;
            int close = raw.indexOf(']');
            if (raw.startsWith("[") && close >= 0) body = raw.substring(close + 1).trim();
            LORE_QUEUE.addLast(new LoreMessage(sender, body, sender.equals("СИСТЕМА")));
            playLoreVoice(sender, body);
            // Lore is rendered only in the custom HUD panel, never in the vanilla chat.
            return false;
        });
        HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("glitch", "screen_glitch"),
            GlitchClient::render
        );
    }

    private static boolean isSoulGem(net.minecraft.world.item.ItemStack stack) {
        return Identifier.fromNamespaceAndPath("glitch", "soul_gem")
            .equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static void playLoreVoice(String sender, String body) {
        String line = body.toLowerCase(java.util.Locale.ROOT);
        net.minecraft.sounds.SoundEvent voice = null;
        if (sender.equals("СИСТЕМА")) {
            if (line.contains("приём") || line.contains("прием")) voice = GlitchSounds.SYSTEM_RECEIVE;
            else if (line.contains("не подходите") || line.contains("кто-нибудь")) voice = GlitchSounds.SYSTEM_WARNING;
            else if (line.contains("временная метка")) voice = GlitchSounds.SYSTEM_TIME;
            else if (line.contains("нарушение ограничения")) voice = GlitchSounds.SYSTEM_BREACH;
        } else {
            if (line.contains("вы не должны были его активировать")) voice = GlitchSounds.UNKNOWN_ACTIVATE;
            else if (line.contains("подождите")) voice = GlitchSounds.UNKNOWN_MULTIPLE;
            else if (line.contains("нет. нет. нет") || line.contains("это не тот момент")) voice = GlitchSounds.UNKNOWN_WRONG_TIME;
            else if (line.contains("смотрит сквозь вас")) voice = GlitchSounds.UNKNOWN_LOOK;
            else if (line.contains("знает ваше имя")) voice = GlitchSounds.UNKNOWN_NAME;
            else if (line.contains("первый контакт завершён") || line.contains("первый контакт завершен")) voice = GlitchSounds.UNKNOWN_FINAL;
        }
        if (voice != null) {
            VOICE_QUEUE.addLast(new VoiceLine(voice, voiceDuration(voice)));
        }
    }

    private static long voiceDuration(net.minecraft.sounds.SoundEvent sound) {
        if (sound == GlitchSounds.SYSTEM_RECEIVE) return 2050L;
        if (sound == GlitchSounds.SYSTEM_WARNING) return 4100L;
        if (sound == GlitchSounds.SYSTEM_TIME) return 2250L;
        if (sound == GlitchSounds.SYSTEM_BREACH) return 3400L;
        if (sound == GlitchSounds.UNKNOWN_ACTIVATE) return 2950L;
        if (sound == GlitchSounds.UNKNOWN_MULTIPLE) return 2950L;
        if (sound == GlitchSounds.UNKNOWN_WRONG_TIME) return 4000L;
        if (sound == GlitchSounds.UNKNOWN_LOOK) return 4450L;
        if (sound == GlitchSounds.UNKNOWN_NAME) return 3750L;
        return 4700L;
    }

    private static void tickLoreVoice(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now < nextVoiceAt || VOICE_QUEUE.isEmpty()) return;
        VoiceLine line = VOICE_QUEUE.removeFirst();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(line.sound(), 1.0F, 1.0F));
        nextVoiceAt = now + line.durationMs();
    }

    private static String loreSender(String message) {
        if (message.startsWith("[СИСТЕМА]") || message.startsWith("[СИГНАЛ /") || message.startsWith("[САМОЦВЕТ]")) return "СИСТЕМА";
        if (message.startsWith("[НЕИЗВЕСТНЫЙ]") || message.startsWith("[???]")) return "НЕИЗВЕСТНЫЙ";
        if (message.startsWith("[GLITCH]") || message.startsWith("[?]")) return "НЕИЗВЕСТНЫЙ";
        return null;
    }

    private static void renderLoreMessage(GuiGraphicsExtractor graphics, Minecraft mc, int sw, int sh) {
        long now = System.currentTimeMillis();
        if (activeLore == null && !LORE_QUEUE.isEmpty()) { activeLore = LORE_QUEUE.removeFirst(); loreStartedAt = now; }
        if (activeLore == null) return;
        long elapsed = now - loreStartedAt;
        int chars = Math.min(activeLore.text().length(), (int)(elapsed / 28L) + 1);
        boolean typed = chars >= activeLore.text().length();
        long visibleFor = typed ? elapsed - activeLore.text().length() * 28L : 0L;
        if (typed && visibleFor > LORE_HOLD_MS) {
            activeLore = LORE_QUEUE.pollFirst();
            loreStartedAt = now;
            return;
        }
        float alpha = Math.min(1.0F, elapsed / (float)LORE_FADE_MS);
        if (typed && visibleFor > LORE_HOLD_MS - LORE_FADE_MS) alpha = Math.min(alpha, Math.max(0.0F, (LORE_HOLD_MS - visibleFor) / (float)LORE_FADE_MS));
        int a = Math.max(0, Math.min(255, (int)(alpha * 238.0F)));
        if (a == 0) return;
        int boxWidth = Math.min(Math.min(560, sw - 28), Math.max(220, mc.font.width(activeLore.text()) + 62));
        int boxHeight = 58;
        int x = (sw - boxWidth) / 2;
        int y = Math.max(12, sh - 104);
        int bg = (a << 24) | (activeLore.system() ? 0x17130B : 0x100D0A);
        int edge = (Math.min(190, a) << 24) | (activeLore.system() ? 0x77633B : 0x594638);
        int accent = (a << 24) | (activeLore.system() ? 0xC4A66A : 0xA88C78);
        graphics.fill(x, y, x + boxWidth, y + boxHeight, bg);
        graphics.fill(x, y, x + boxWidth, y + 1, edge);
        graphics.fill(x, y + boxHeight - 1, x + boxWidth, y + boxHeight, edge);
        graphics.fill(x, y, x + 1, y + boxHeight, edge);
        graphics.fill(x + boxWidth - 1, y, x + boxWidth, y + boxHeight, edge);
        graphics.fill(x + 13, y + 12, x + 15, y + boxHeight - 12, accent);
        String header = activeLore.system() ? "С И С Т Е М А" : "НЕИЗВЕСТНЫЙ / ВХОДЯЩЕЕ СООБЩЕНИЕ";
        int headerColor = (a << 24) | (activeLore.system() ? 0xB9A47A : 0xA89A8C);
        graphics.text(mc.font, header, x + 25, y + 9, headerColor, false);
        String visible = activeLore.text().substring(0, chars);
        int textColor = (a << 24) | (activeLore.system() ? 0xE2D9C5 : 0xE6DED4);
        int textX = x + 25;
        int textY = y + 29;
        graphics.text(mc.font, visible, textX, textY, textColor, false);
        if (!typed || now / 450L % 2L == 0L) { int cursorX = textX + mc.font.width(visible) + 2; graphics.fill(cursorX, textY, cursorX + 5, textY + mc.font.lineHeight, accent); }
    }
    private record SkyVoid(float x, float y, float radius, float phase, float drift) {}
    private static SkyVoid[] skyVoids = new SkyVoid[0];

    private static void renderBlackSky(GuiGraphicsExtractor graphics, Minecraft mc, int sw, int sh) {
        if (blackSkyStartedAt == 0L || mc.player == null) return;
        long elapsed = System.currentTimeMillis() - blackSkyStartedAt;
        if (elapsed < 0 || elapsed >= blackSkyDurationMs) {
            blackSkyStartedAt = 0L;
            skyVoids = new SkyVoid[0];
            return;
        }
        double pitch = Math.toRadians(mc.player.getXRot());
        int horizon = (int)(sh * 0.5 - Math.tan(pitch) * (sh * 0.5 / Math.tan(Math.toRadians(35.0))));
        int skyHeight = Math.max(0, Math.min(sh, horizon));
        if (skyHeight < 2) return;

        // Keep the daytime sky recognizable; the anomaly is a set of black voids,
        // not a white flash or a solid black overlay.
        float fadeIn = Math.min(1.0F, elapsed / 2800.0F);
        float fadeOut = Math.min(1.0F, Math.max(0.0F, (blackSkyDurationMs - elapsed) / 3500.0F));
        int alpha = (int)(fadeIn * fadeOut * 24.0F);
        if (alpha > 0) graphics.fill(0, 0, sw, skyHeight, (alpha << 24));

        if (skyVoids.length == 0) {
            Random r = new Random(blackSkyStartedAt ^ 0x5A17B1AC);
            skyVoids = new SkyVoid[4];
            for (int i = 0; i < skyVoids.length; i++) {
                float x = 0.07F + r.nextFloat() * 0.86F;
                float y = 0.10F + r.nextFloat() * 0.76F;
                float radius = Math.max(6.0F, Math.min(sw, sh) * (0.013F + r.nextFloat() * 0.014F));
                skyVoids[i] = new SkyVoid(x, y, radius, r.nextFloat() * 6.28318F,
                    0.12F + r.nextFloat() * 0.22F);
            }
        }

        double seconds = elapsed / 1000.0D;
        for (SkyVoid v : skyVoids) {
            int cx = (int)((v.x() + Math.sin(seconds * v.drift() + v.phase()) * 0.006D) * sw);
            int cy = (int)((v.y() + Math.sin(seconds * v.drift() * 0.63D + v.phase()) * 0.009D) * skyHeight);
            int radius = Math.max(3, (int)v.radius());
            int a = (int)(fadeIn * fadeOut * 255.0F);
            // A very restrained soft edge gives the holes depth without a glowing ring.
            drawVoidCircle(graphics, cx, cy, radius + 3, (a * 42) / 255, 0xFF202027);
            drawVoidCircle(graphics, cx, cy, radius, a, 0xFF050509);
        }
    }

    private static void drawVoidCircle(GuiGraphicsExtractor graphics, int cx, int cy, int radius, int alpha, int rgb) {
        int color = (alpha << 24) | (rgb & 0x00FFFFFF);
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int)Math.sqrt(Math.max(0, radius * radius - dy * dy));
            graphics.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    private static void renderPowerIcon(GuiGraphicsExtractor graphics, int x, int y, String power) {
        int c = switch (power) {
            case "time" -> 0xFFFFD66E;
            case "space" -> 0xFF8EDBFF;
            case "illusion" -> 0xFFC69BFF;
            case "shield" -> 0xFF8DFFB0;
            default -> 0xFFEAD8FF;
        };
        int dark = 0xFF21182B;
        // 14x14 pixel-art silhouettes, drawn with GUI fills for crisp scaling.
        graphics.fill(x + 2, y, x + 12, y + 2, dark);
        graphics.fill(x, y + 2, x + 14, y + 12, dark);
        graphics.fill(x + 2, y + 12, x + 12, y + 14, dark);
        switch (power) {
            case "time" -> {
                graphics.fill(x + 3, y + 2, x + 11, y + 10, c);
                graphics.fill(x + 6, y + 3, x + 8, y + 7, dark);
                graphics.fill(x + 7, y + 6, x + 10, y + 8, dark);
                graphics.fill(x + 6, y + 10, x + 8, y + 12, c);
            }
            case "space" -> {
                graphics.fill(x + 3, y + 2, x + 11, y + 4, c);
                graphics.fill(x + 2, y + 4, x + 4, y + 10, c);
                graphics.fill(x + 10, y + 4, x + 12, y + 10, c);
                graphics.fill(x + 3, y + 10, x + 11, y + 12, c);
                graphics.fill(x + 6, y + 5, x + 8, y + 9, 0xFF10101C);
            }
            case "illusion" -> {
                graphics.fill(x + 3, y + 4, x + 11, y + 10, c);
                graphics.fill(x + 5, y + 2, x + 9, y + 12, c);
                graphics.fill(x + 6, y + 5, x + 9, y + 9, dark);
                graphics.fill(x + 7, y + 6, x + 8, y + 8, 0xFFFFFFFF);
            }
            case "shield" -> {
                graphics.fill(x + 3, y + 2, x + 11, y + 4, c);
                graphics.fill(x + 2, y + 4, x + 12, y + 8, c);
                graphics.fill(x + 3, y + 8, x + 11, y + 10, c);
                graphics.fill(x + 5, y + 10, x + 9, y + 12, c);
                graphics.fill(x + 6, y + 4, x + 8, y + 9, dark);
                graphics.fill(x + 5, y + 6, x + 9, y + 8, dark);
            }
            default -> graphics.fill(x + 4, y + 4, x + 10, y + 10, c);
        }
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        boolean cutscene = mc.player.hasEffect(GlitchEffects.CUTSCENE);
        int sw = graphics.guiWidth();
        int sh = graphics.guiHeight();
        renderLoreMessage(graphics, mc, sw, sh);
        tickLoreVoice(mc);
        if (soulPowerUnlocked) {
            String hint = "R — ИСПОЛЬЗОВАТЬ";
            int x = Math.max(8, sw / 2 - 235), y = sh - 17;
            graphics.fill(x - 5, y - 4, x + mc.font.width(hint) + 5, y + mc.font.lineHeight + 4, 0xB0181025);
            graphics.text(mc.font, "◆", x, y, 0xFFE0B4FF, true);
            graphics.text(mc.font, hint, x + 13, y, 0xFFEAD8FF, true);
            // Compact pixel icon identifies the player's assigned ability beside the R hint.
            renderPowerIcon(graphics, x + 17 + mc.font.width(hint), y - 1, soulPower);
        }
        renderBlackSky(graphics, mc, sw, sh);

        if (!cutscene && !mc.player.hasEffect(GlitchEffects.GLITCH)) return;

        if (cutscene) {
            // The first five seconds are a synchronized full-screen SIGNAL DETECTED card.
            var cutsceneEffect = mc.player.getEffect(GlitchEffects.CUTSCENE);
            int elapsedTicks = cutsceneEffect == null ? 100 : Math.max(0, 800 - cutsceneEffect.getDuration());
            if (elapsedTicks < 100) {
                // Hard cut to black: no fade. Jitter the title and tear the image in short bursts.
                long shakeFrame = System.currentTimeMillis() / 35L;
                Random shake = new Random(shakeFrame * 0x9E3779B97F4A7C15L);
                int screenShiftX = shake.nextInt(9) - 4;
                int screenShiftY = shake.nextInt(7) - 3;
                graphics.fill(0, 0, sw, sh, 0xFF000000);
                // Brief horizontal signal tears make the otherwise black screen feel unstable.
                for (int i = 0; i < 7; i++) {
                    int y = shake.nextInt(Math.max(1, sh));
                    int height = 1 + shake.nextInt(4);
                    int left = Math.max(0, screenShiftX + shake.nextInt(13) - 6);
                    int right = Math.min(sw, sw + screenShiftX + shake.nextInt(13) - 6);
                    if (right > left) graphics.fill(left, y, right, Math.min(sh, y + height),
                        shake.nextInt(4) == 0 ? 0x22FFFFFF : 0x1800FF55);
                }
                String signal = "𝚂𝚒𝚐𝚗𝚊𝚕 𝚍𝚎𝚝𝚎𝚌𝚝𝚎𝚍";
                int textX = (sw - mc.font.width(signal)) / 2 + screenShiftX + shake.nextInt(7) - 3;
                int textY = (sh - mc.font.lineHeight) / 2 + screenShiftY + shake.nextInt(5) - 2;
                graphics.text(mc.font, signal, textX, textY, 0xFFFFFFFF, true);
                return;
            }

            // Layered translucent borders create a soft cinematic vignette.
            int layers = 18;
            for (int i = 0; i < layers; i++) {
                int insetX = i * Math.max(1, sw / 90);
                int insetY = i * Math.max(1, sh / 90);
                int alpha = Math.max(5, 76 - i * 4);
                int shade = (alpha << 24);
                graphics.fill(insetX, insetY, sw - insetX, Math.min(sh, insetY + 2), shade);
                graphics.fill(insetX, Math.max(0, sh - insetY - 2), sw - insetX, sh - insetY, shade);
                graphics.fill(insetX, insetY, Math.min(sw, insetX + 2), sh - insetY, shade);
                graphics.fill(Math.max(0, sw - insetX - 2), insetY, sw - insetX, sh - insetY, shade);
            }
        }
        if (!mc.player.hasEffect(GlitchEffects.GLITCH)) return;
        // A higher amplifier marks the rare black-sky anomaly; keep the base HUD corruption intact.
        var activeGlitch = mc.player.getEffect(GlitchEffects.GLITCH);
        if (activeGlitch != null && activeGlitch.getAmplifier() >= 1) {
            graphics.fill(0, 0, sw, sh, 0xD9000000);
            Random skyNoise = new Random(System.currentTimeMillis() / 90L);
            for (int i = 0; i < 95; i++) {
                int x = skyNoise.nextInt(Math.max(1, sw));
                int y = skyNoise.nextInt(Math.max(1, sh / 2));
                int color = switch (skyNoise.nextInt(4)) {
                    case 0 -> 0xAA00FF55;
                    case 1 -> 0xAAFF00D9;
                    case 2 -> 0xAAD9FFFF;
                    default -> 0xAAE8FFF0;
                };
                graphics.fill(x, y, Math.min(sw, x + 1 + skyNoise.nextInt(4)),
                    Math.min(sh / 2, y + 1 + skyNoise.nextInt(2)), color);
            }
        }
        if (sw <= 0 || sh <= 0) return;

        long now = System.currentTimeMillis();
        if (now >= nextShuffle || bands.length == 0) {
            frame++;
            int bandCount = 5 + RANDOM.nextInt(9);
            bands = new Band[bandCount];
            for (int i = 0; i < bandCount; i++) {
                int h = 2 + RANDOM.nextInt(Math.max(3, sh / 13));
                int y = RANDOM.nextInt(sh);
                int offset = RANDOM.nextInt(41) - 20;
                int color = switch (RANDOM.nextInt(5)) {
                    case 0 -> 0xFF00FF;
                    case 1 -> 0x00FFFF;
                    case 2 -> 0xB7FF00;
                    case 3 -> 0x101810;
                    default -> 0xE8FFF0;
                };
                bands[i] = new Band(y, h, offset, color, 65 + RANDOM.nextInt(105));
            }

            int count = 55 + RANDOM.nextInt(90);
            blocks = new Block[count];
            for (int i = 0; i < count; i++) {
                int size = 2 + RANDOM.nextInt(Math.max(3, Math.min(sw, sh) / 35));
                int w = size;
                int h = size;
                int color = switch (RANDOM.nextInt(6)) {
                    case 0 -> 0x00FF38;
                    case 1 -> 0xA6FF00;
                    case 2 -> 0xFF00D9;
                    case 3 -> 0x00DFFF;
                    case 4 -> 0x050907;
                    default -> 0xDFFFF0;
                };
                blocks[i] = new Block(RANDOM.nextInt(sw), RANDOM.nextInt(sh), w, h, color);
            }
            if (RANDOM.nextInt(5) == 0) {
                darkenAlpha = 75 + RANDOM.nextInt(95);
                darkenUntil = now + 100 + RANDOM.nextInt(220);
            }
            nextShuffle = now + 45 + RANDOM.nextInt(105);
        }

        // Occasional full-screen blackouts, with randomized duration and opacity.
        if (now < darkenUntil) {
            graphics.fill(0, 0, sw, sh, (darkenAlpha << 24));
        }

        // Large, torn horizontal signal slices with separated RGB-like color layers.
        for (Band b : bands) {
            int x = Math.max(0, b.offset);
            int right = Math.min(sw, sw + b.offset);
            if (right <= x) continue;
            int color = (b.alpha << 24) | b.color;
            graphics.fill(x, b.y, right, Math.min(sh, b.y + b.height), color);
            if (b.color == 0xFF00FF || b.color == 0x00FFFF) {
                int split = Math.max(1, b.height / 3);
                graphics.fill(Math.max(0, x - 5), Math.min(sh - 1, b.y + split),
                    Math.max(1, right - 5), Math.min(sh, b.y + split + 1), 0xA000FF40);
            }
        }

        // Green-black corruption clusters, concentrated in irregular digital patches.
        int clusterCount = 2 + (frame % 3);
        for (int c = 0; c < clusterCount; c++) {
            int cx = RANDOM.nextInt(sw);
            int cy = RANDOM.nextInt(sh);
            int radiusX = Math.max(12, sw / (7 + RANDOM.nextInt(5)));
            int radiusY = Math.max(8, sh / (5 + RANDOM.nextInt(5)));
            for (int i = 0; i < 13; i++) {
                int x = cx + RANDOM.nextInt(radiusX * 2) - radiusX;
                int y = cy + RANDOM.nextInt(radiusY * 2) - radiusY;
                int w = 3 + RANDOM.nextInt(Math.max(4, radiusX / 2));
                int h = 2 + RANDOM.nextInt(Math.max(3, radiusY / 3));
                int color = switch (RANDOM.nextInt(4)) {
                    case 0 -> 0x9A00FF32;
                    case 1 -> 0xA5B6FF00;
                    case 2 -> 0x99000908;
                    default -> 0x7000D94A;
                };
                graphics.fill(Math.max(0, x), Math.max(0, y),
                    Math.min(sw, x + w), Math.min(sh, y + h), color);
            }
        }

        // Thin coordinate markers for nearby players, visible only to glitched clients.
        if (mc.level != null) {
            double yaw = Math.toRadians(mc.player.getYRot());
            int centerX = sw / 2;
            int centerY = sh / 2;
            for (var other : mc.level.players()) {
                if (other == mc.player || other.isRemoved()) continue;
                double dx = other.getX() - mc.player.getX();
                double dz = other.getZ() - mc.player.getZ();
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > 96.0) continue;
                double angle = Math.atan2(dx, dz) - yaw;
                int radius = 18 + (int)(Math.min(distance, 96.0) / 96.0 * 76.0);
                int mx = centerX + (int)(Math.sin(angle) * radius);
                int my = centerY - (int)(Math.cos(angle) * radius);
                mx = Math.max(3, Math.min(sw - 4, mx));
                my = Math.max(3, Math.min(sh - 4, my));
                int c = 0xD000FF55;
                graphics.fill(mx - 3, my - 2, mx + 4, my - 1, c);
                graphics.fill(mx - 3, my + 2, mx + 4, my + 3, c);
                graphics.fill(mx - 3, my - 1, mx - 2, my + 2, c);
                graphics.fill(mx + 3, my - 1, mx + 4, my + 2, c);
                String coords = (int)Math.floor(other.getX()) + " " +
                    (int)Math.floor(other.getY()) + " " + (int)Math.floor(other.getZ());
                graphics.text(mc.font, coords, mx + 5, my - 3, 0xCCB7FFCC, true);
            }
        }

        // Sky-only static: estimate the visible sky region from the camera pitch.
        // Positive pitch looks downward and moves the horizon toward the top;
        // negative pitch looks upward and exposes more sky.
        double pitch = Math.toRadians(mc.player.getXRot());
        double halfVerticalFov = Math.toRadians(35.0);
        int horizonY = (int) (sh * 0.5 - Math.tan(pitch) * (sh * 0.5 / Math.tan(halfVerticalFov)));
        int skyHeight = Math.max(0, Math.min(sh, horizonY));
        int skyPixels = 260 + RANDOM.nextInt(180);
        for (int i = 0; i < skyPixels && skyHeight > 0; i++) {
            int nx = RANDOM.nextInt(sw);
            int ny = RANDOM.nextInt(skyHeight);
            int alpha = 42 + RANDOM.nextInt(105);
            int tint = switch (RANDOM.nextInt(5)) {
                case 0 -> 0x00FF55;
                case 1 -> 0xB7FF00;
                case 2 -> 0xD9FFFF;
                case 3 -> 0xFF00D9;
                default -> 0x090D0A;
            };
            int pixelW = 1 + RANDOM.nextInt(4);
            int pixelH = 1 + RANDOM.nextInt(3);
            graphics.fill(nx, ny, Math.min(sw, nx + pixelW),
                Math.min(skyHeight, ny + pixelH), (alpha << 24) | tint);
        }

        // Occasional short horizontal static streaks across the corrupted sky.
        for (int i = 0; i < 9 && skyHeight > 0; i++) {
            int y = RANDOM.nextInt(skyHeight);
            int x = RANDOM.nextInt(sw);
            int width = Math.min(sw - x, 8 + RANDOM.nextInt(Math.max(9, sw / 7)));
            int color = switch (RANDOM.nextInt(4)) {
                case 0 -> 0x9900FF55;
                case 1 -> 0x99B7FF00;
                case 2 -> 0x99FF00D9;
                default -> 0x99D9FFFF;
            };
            graphics.fill(x, y, x + width, Math.min(skyHeight, y + 1 + RANDOM.nextInt(2)), color);
        }

        // Fine digital static and occasional bright corrupted pixels.
        for (Block b : blocks) {
            int alpha = 45 + RANDOM.nextInt(115);
            int color = (alpha << 24) | b.color;
            graphics.fill(b.x, b.y, Math.min(sw, b.x + b.width),
                Math.min(sh, b.y + b.height), color);
        }

        // A few full-width scanline tears anchor the effect to the whole image.
        if (frame % 2 == 0) {
            int y = RANDOM.nextInt(sh);
            graphics.fill(0, y, sw, Math.min(sh, y + 1 + RANDOM.nextInt(3)), 0x5500FF35);
        }
    }
}
