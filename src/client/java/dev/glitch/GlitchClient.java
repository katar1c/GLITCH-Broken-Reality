package dev.glitch;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.Random;

public final class GlitchClient implements ClientModInitializer {
    private static final int COUNT = 13;
    private static final Rect[] RECTS = new Rect[COUNT];
    private static final Random RANDOM = new Random();
    private static long nextShuffle;

    private static final class Rect {
        int x, y, w, h, color;
        void randomize(int sw, int sh) {
            w = 35 + RANDOM.nextInt(Math.max(36, sw / 4));
            h = 12 + RANDOM.nextInt(42);
            x = RANDOM.nextInt(Math.max(1, sw - w));
            y = RANDOM.nextInt(Math.max(1, sh - h));
            int[] colors = {0xDD00FFFF, 0xDD1800FF, 0xDDEE00CC, 0xDDEE0000, 0xDDEEFF00, 0xEE050505};
            color = colors[RANDOM.nextInt(colors.length)];
        }
    }

    @Override
    public void onInitializeClient() {
        HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("glitch", "screen_glitch"),
            GlitchClient::render
        );
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING)) return;

        int sw = graphics.guiWidth();
        int sh = graphics.guiHeight();
        long now = System.currentTimeMillis();

        if (now >= nextShuffle) {
            for (int i = 0; i < COUNT; i++) {
                if (RECTS[i] == null) RECTS[i] = new Rect();
                if (RANDOM.nextFloat() < 0.78f) RECTS[i].randomize(sw, sh);
            }
            nextShuffle = now + 90 + RANDOM.nextInt(240);
        }

        for (Rect rect : RECTS) {
            if (rect == null) continue;
            graphics.fill(rect.x, rect.y, rect.x + rect.w, rect.y + rect.h, rect.color);
            graphics.fill(rect.x + 3, rect.y + 3, rect.x + rect.w - 3, rect.y + rect.h - 3, 0xCC050505);
        }
    }
}
