package dev.glitch;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.Random;

public final class GlitchClient implements ClientModInitializer {
    private static final int COUNT = 34;
    private static final Rect[] RECTS = new Rect[COUNT];
    private static final Random RANDOM = new Random();
    private static long nextShuffle;

    private static final class Rect {
        float x, y, targetX, targetY;
        int w, h, color;
        float alpha;
        void randomize(int sw, int sh) {
            w = 22 + RANDOM.nextInt(Math.max(24, sw / 3));
            h = 3 + RANDOM.nextInt(25);
            targetX = RANDOM.nextInt(Math.max(1, sw - w));
            targetY = RANDOM.nextInt(Math.max(1, sh - h));
            int[] colors = {
                0xFF00F0FF, 0xFFFF00D4, 0xFF5B35FF, 0xFFFF244A,
                0xFFB8FF00, 0xFFFFFFFF, 0xFF080808
            };
            color = colors[RANDOM.nextInt(colors.length)];
            alpha = 0.48f + RANDOM.nextFloat() * 0.52f;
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
                if (RECTS[i] == null) {
                    RECTS[i] = new Rect();
                    RECTS[i].x = RANDOM.nextInt(Math.max(1, sw));
                    RECTS[i].y = RANDOM.nextInt(Math.max(1, sh));
                }
                if (RANDOM.nextFloat() < 0.88f) RECTS[i].randomize(sw, sh);
            }
            nextShuffle = now + 65 + RANDOM.nextInt(170);
        }

        // Every fragment independently glides toward a new random screen position.
        for (int i = 0; i < COUNT; i++) {
            Rect r = RECTS[i];
            if (r == null) continue;
            float speed = 0.12f + (i % 5) * 0.035f;
            r.x += (r.targetX - r.x) * speed;
            r.y += (r.targetY - r.y) * speed;

            int x = Math.round(r.x), y = Math.round(r.y);
            int alpha = Math.max(35, Math.min(230, (int)(r.alpha * (150 + RANDOM.nextInt(81)))));
            int color = (alpha << 24) | (r.color & 0x00FFFFFF);

            // Offset RGB channels create a chromatic-aberration edge.
            graphics.fill(x - 3, y, x + r.w - 3, y + r.h, 0x887800FF);
            graphics.fill(x + 3, y + 1, x + r.w + 3, y + r.h + 1, 0x8800FFFF);
            graphics.fill(x, y, x + r.w, y + r.h, color);
            if (r.h > 9) graphics.fill(x + 2, y + 2, x + r.w - 2, y + r.h - 2, 0xAA08090F);
        }

        // Brief horizontal data tears and dark scan bands.
        for (int i = 0; i < 7; i++) {
            if (RANDOM.nextFloat() < 0.72f) {
                int y = RANDOM.nextInt(Math.max(1, sh));
                int x = RANDOM.nextInt(Math.max(1, sw));
                int width = Math.min(sw - x, 35 + RANDOM.nextInt(Math.max(36, sw / 2)));
                int height = 1 + RANDOM.nextInt(5);
                int[] tearColors = {0xBB00EFFF, 0xBBFF00C8, 0xAAFFFFFF, 0xBBFF263D};
                graphics.fill(x, y, x + width, y + height, tearColors[RANDOM.nextInt(tearColors.length)]);
            }
        }
        if (RANDOM.nextFloat() < 0.20f) {
            int y = RANDOM.nextInt(Math.max(1, sh));
            graphics.fill(0, y, sw, Math.min(sh, y + 2), 0x44000000);
        }
    }
}
