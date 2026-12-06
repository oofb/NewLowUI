package dev.lowui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Per-screen background state: frame timing, smoothed accent colour, mouse parallax,
 * edge hover glow (left / right / top / bottom), dimming and vignette.
 */
public final class Backdrop {
    private long last = System.nanoTime();
    private float px, py;
    private final float[] edge = new float[4];

    /** Seconds since the previous frame (clamped). */
    public float dt;
    /** Current accent colour 0xRRGGBB, smoothed. */
    public int accent = 0x66CCFF;

    public void frame(GuiGraphicsExtractor g, Minecraft mc, int w, int h, int mx, int my, float extraDim) {
        LowConfig c = LowConfig.get();
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1_000_000_000f);
        last = now;
        float speed = c.animSpeed / 100f;

        accent = MediaPlayer.I.accent(dt);

        // parallax: background drifts slightly against the mouse
        float tx = (mx / (float) Math.max(1, w)) * 2f - 1f;
        float ty = (my / (float) Math.max(1, h)) * 2f - 1f;
        float k = 1f - (float) Math.exp(-dt * 5f * speed);
        px += (tx - px) * k;
        py += (ty - py) * k;
        int margin = Math.round(Math.max(w, h) * 0.03f);
        float amt = c.parallax / 100f;
        MediaPlayer.I.draw(g, mc, w, h, -px * margin * amt, -py * margin * amt, margin, accent);

        // dim + vignette
        float dim = Ui.clamp(c.dim / 100f + extraDim, 0f, 0.95f);
        if (dim > 0f) g.fill(0, 0, w, h, Ui.argb(dim, 0x000000));
        g.fillGradient(0, 0, w, Math.round(h * 0.25f), Ui.argb(0.45f, 0x000000), 0x00000000);
        g.fillGradient(0, Math.round(h * 0.7f), w, h, 0x00000000, Ui.argb(0.55f, 0x000000));

        // edge hover glow
        if (c.edgeGlow) {
            float zone = Math.max(36f, Math.min(w, h) * 0.12f);
            float[] target = {
                    1f - Ui.clamp(mx / zone, 0f, 1f),
                    1f - Ui.clamp((w - mx) / zone, 0f, 1f),
                    1f - Ui.clamp(my / zone, 0f, 1f),
                    1f - Ui.clamp((h - my) / zone, 0f, 1f)
            };
            float ke = 1f - (float) Math.exp(-dt * 9f * speed);
            for (int i = 0; i < 4; i++) {
                edge[i] += (Ui.smooth(target[i]) - edge[i]) * ke;
            }
            Ui.edgeGlow(g, w, h, edge, accent);
        }
    }
}
