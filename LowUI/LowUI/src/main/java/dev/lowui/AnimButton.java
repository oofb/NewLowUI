package dev.lowui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A text button with hover animation. The highlight sweeps in from whichever side the
 * mouse entered, the label slides, a bar grows, and the glow brightens.
 * All colours are derived from the background's accent colour.
 */
public final class AnimButton {
    public String label;
    public Runnable action;
    public int x, y, w, h;
    public float hover;
    private boolean fromRight;
    private boolean wasInside;

    public AnimButton(String label, int x, int y, int w, int h, Runnable action) {
        this.label = label;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.action = action;
    }

    public boolean contains(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public void update(float dt, double mx, double my, float speed) {
        boolean inside = contains(mx, my);
        if (inside && !wasInside) fromRight = mx > x + w / 2.0;
        wasInside = inside;
        float target = inside ? 1f : 0f;
        hover += (target - hover) * (1f - (float) Math.exp(-dt * 14f * speed));
        if (Math.abs(target - hover) < 0.002f) hover = target;
    }

    public void render(GuiGraphicsExtractor g, Font font, LowConfig c, int accent, float alpha, float slide) {
        if (alpha <= 0.01f) return;
        int bx = x + Math.round(slide);
        float hv = Ui.smooth(hover);
        boolean center = c.align.equals("center");

        int dark = Ui.lerpRgb(0x000000, accent, 0.22f); // dark panel colour from the background

        int sweepW = Math.round(w * hv);
        int sx0 = fromRight ? bx + w - sweepW : bx;
        int sx1 = sx0 + sweepW;

        switch (c.buttonStyle) {
            case "filled" -> {
                g.fill(bx, y, bx + w, y + h, Ui.argb(0.45f * alpha, dark));
                if (sweepW > 0) g.fill(sx0, y, sx1, y + h, Ui.argb(0.45f * alpha * hv, accent));
                Ui.outline(g, bx, y, w, h, Ui.argb(alpha * (0.18f + 0.6f * hv), accent));
            }
            case "outline" -> {
                Ui.outline(g, bx, y, w, h, Ui.argb(alpha * (0.22f + 0.7f * hv), accent));
                if (sweepW > 0) g.fill(sx0, y, sx1, y + h, Ui.argb(0.22f * alpha * hv, accent));
            }
            default -> { // minimal
                if (sweepW > 0) g.fill(sx0, y, sx1, y + h, Ui.argb(0.22f * alpha * hv, accent));
                int barH = Math.round(h * hv);
                if (barH > 0) {
                    int by = y + (h - barH) / 2;
                    int barX = fromRight ? bx + w - 2 : bx;
                    g.fill(barX, by, barX + 2, by + barH, Ui.argb(alpha, accent));
                }
            }
        }

        int textW = font.width(label);
        int tx = center ? bx + (w - textW) / 2 : bx + 8 + Math.round(5f * hv);
        int ty = y + (h - 8) / 2;
        // text colour: tinted with the accent when idle, brighter (still tinted) when hovered
        int idle = Ui.lerpRgb(0xC8C8C8, accent, 0.55f);
        int rgb = Ui.lerpRgb(idle, Ui.lerpRgb(0xFFFFFF, accent, 0.25f), hv);
        float glow = (c.glow / 100f) * (0.5f + 0.5f * hv);
        Ui.glowText(g, font, label, tx, ty, rgb, accent, glow, alpha);

        if (!center && hv > 0.05f) {
            Ui.glowText(g, font, ">", bx + w - 12 - Math.round(3f * (1f - hv)), ty,
                    Ui.lerpRgb(0xFFFFFF, accent, 0.25f), accent, glow, alpha * hv);
        }
    }
}
