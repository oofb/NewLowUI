package dev.lowui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small drawing + math helpers. Only the default Minecraft font is ever used. */
public final class Ui {
    private Ui() {
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    public static int argb(float alpha, int rgb) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    public static int lerpRgb(int a, int b, float t) {
        t = clamp(t, 0f, 1f);
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    public static float easeOut(float t) {
        t = clamp(t, 0f, 1f);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    public static float smooth(float t) {
        t = clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static final int[][] DIRS = {
            {-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}
    };

    /**
     * Text with a soft glow in the accent colour. Glow is faked with stacked low-alpha copies,
     * which keeps it on the plain Minecraft font.
     */
    public static void glowText(GuiGraphicsExtractor g, Font font, String text, int x, int y,
                                int rgb, int accent, float glow, float alpha) {
        if (alpha <= 0.01f) return;
        glow = clamp(glow, 0f, 1f);
        if (glow > 0.02f) {
            float[] layer = {0.26f, 0.13f, 0.06f};
            for (int r = 1; r <= 3; r++) {
                if (r == 3 && glow < 0.5f) break;
                int col = argb(alpha * glow * layer[r - 1], accent);
                for (int[] d : DIRS) {
                    g.text(font, text, x + d[0] * r, y + d[1] * r, col, false);
                }
            }
        }
        g.text(font, text, x, y, argb(alpha, rgb), false);
    }

    public static void glowTextCentered(GuiGraphicsExtractor g, Font font, String text, int cx, int y,
                                        int rgb, int accent, float glow, float alpha) {
        glowText(g, font, text, cx - font.width(text) / 2, y, rgb, accent, glow, alpha);
    }

    /** Glow bands that fade in from a screen edge. p = {left, right, top, bottom}, each 0..1. */
    public static void edgeGlow(GuiGraphicsExtractor g, int w, int h, float[] p, int accent) {
        final int slices = 20, size = 3;
        for (int i = 0; i < slices; i++) {
            float f = 1f - i / (float) slices;
            f = f * f;
            int o = i * size;
            if (p[0] > 0.01f) g.fill(o, 0, o + size, h, argb(p[0] * 0.42f * f, accent));
            if (p[1] > 0.01f) g.fill(w - o - size, 0, w - o, h, argb(p[1] * 0.42f * f, accent));
            if (p[2] > 0.01f) g.fill(0, o, w, o + size, argb(p[2] * 0.42f * f, accent));
            if (p[3] > 0.01f) g.fill(0, h - o - size, w, h - o, argb(p[3] * 0.42f * f, accent));
        }
        if (p[0] > 0.01f) g.fill(0, 0, 1, h, argb(p[0] * 0.9f, accent));
        if (p[1] > 0.01f) g.fill(w - 1, 0, w, h, argb(p[1] * 0.9f, accent));
        if (p[2] > 0.01f) g.fill(0, 0, w, 1, argb(p[2] * 0.9f, accent));
        if (p[3] > 0.01f) g.fill(0, h - 1, w, h, argb(p[3] * 0.9f, accent));
    }
}
