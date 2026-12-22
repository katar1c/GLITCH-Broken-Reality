package dev.glitch;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.Random;

public final class GlitchClient implements ClientModInitializer {
    private static final int COUNT = 7;
    private static final Rect[] RECTS = new Rect[COUNT];
    private static final Random RANDOM = new Random();
    private static long nextShuffle;

    private static final class Rect {
        float x, y, targetX, targetY;
        int w, h, color;
        float alpha;
        void randomize(int sw, int sh) {
            w = 8 + RANDOM.nextInt(15);
            h = w;
            targetX = RANDOM.nextInt(Math.max(1, sw - w));
            targetY = RANDOM.nextInt(Math.max(1, sh - h));
            int[] colors = {
                0xFF00F0FF, 0xFFFF00D4, 0xFF5B35FF, 0xFFFF244A,
                0xFFB8FF00, 0xFFFFFFFF, 0xFF080808
            };
            color = colors[RANDOM.nextInt(colors.length)];
            alpha = 0.22f + RANDOM.nextFloat() * 0.18f;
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

            // Simple translucent fragments: no outline or inner border.
            graphics.fill(x, y, x + r.w, y + r.h, color);
        }


    }
}
