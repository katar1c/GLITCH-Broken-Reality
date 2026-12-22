package dev.glitch;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Random;

public final class GlitchClient implements ClientModInitializer {
    private static final int COUNT = 13;
    private static final Rect[] RECTS = new Rect[COUNT];
    private static final Random RANDOM = new Random();
    private static long nextShuffle;

    private static final class Rect {
        float x, y, w, h;
        int color;
        Rect(int sw, int sh) { randomize(sw, sh); }
        void randomize(int sw, int sh) {
            w = 35 + RANDOM.nextInt(Math.max(36, sw / 4));
            h = 12 + RANDOM.nextInt(42);
            x = RANDOM.nextInt(Math.max(1, sw - (int)w));
            y = RANDOM.nextInt(Math.max(1, sh - (int)h));
            int[] colors = {0xDD00FFFF, 0xDD1800FF, 0xDDEE00CC, 0xDDEE0000, 0xDDEEFF00, 0xEE050505};
            color = colors[RANDOM.nextInt(colors.length)];
        }
    }

    @Override public void onInitializeClient() {
        HudRenderCallback.EVENT.register((graphics, tickCounter) -> render(graphics));
    }

    private static void render(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING)) return;
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        long now = System.currentTimeMillis();
        if (now >= nextShuffle) {
            for (int i = 0; i < COUNT; i++) {
                if (RECTS[i] == null) RECTS[i] = new Rect(sw, sh);
                else if (RANDOM.nextFloat() < 0.78f) RECTS[i].randomize(sw, sh);
            }
            nextShuffle = now + 90 + RANDOM.nextInt(240);
        }
        for (Rect r : RECTS) {
            if (r == null) continue;
            graphics.fill((int)r.x, (int)r.y, (int)(r.x + r.w), (int)(r.y + r.h), r.color);
            graphics.fill((int)r.x + 3, (int)r.y + 3, (int)(r.x + r.w - 3), (int)(r.y + r.h - 3), 0xCC050505);
        }
    }
}
