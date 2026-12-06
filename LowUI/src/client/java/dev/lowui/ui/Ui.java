package dev.lowui.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small drawing + math helpers. Only the default Minecraft font is ever used. */
public final class Ui {
	private Ui() {}

	public static float clamp01(float v) { return v < 0f ? 0f : Math.min(v, 1f); }

	public static float easeOut(float t) {
		float u = 1f - clamp01(t);
		return 1f - u * u * u;
	}

	/** Frame-rate independent exponential approach. */
	public static float approach(float cur, float target, float dt, float rate) {
		float k = 1f - (float) Math.exp(-rate * dt);
		return cur + (target - cur) * k;
	}

	public static int lerp(int a, int b, float t) {
		t = clamp01(t);
		int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
		int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
		int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
		return (r << 16) | (g << 8) | bl;
	}

	public static int argb(int rgb, float alpha) {
		return (Math.round(clamp01(alpha) * 255f) << 24) | (rgb & 0xFFFFFF);
	}

	public static boolean in(int mx, int my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	public static int width(String s) { return Minecraft.getInstance().font.width(s); }

	public static String ellipsize(String s, int max) {
		return s.length() <= max ? s : s.substring(0, Math.max(1, max - 2)) + "..";
	}

	public static void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int rgb, float a) {
		if (a <= 0.004f || x2 <= x1 || y2 <= y1) return;
		g.fill(x1, y1, x2, y2, argb(rgb, a));
	}

	public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int rgb, float a) {
		fill(g, x, y, x + w, y + 1, rgb, a);
		fill(g, x, y + h - 1, x + w, y + h, rgb, a);
		fill(g, x, y + 1, x + 1, y + h - 1, rgb, a);
		fill(g, x + w - 1, y + 1, x + w, y + h - 1, rgb, a);
	}

	public static void text(GuiGraphicsExtractor g, String s, int x, int y, int rgb, float a, boolean shadow) {
		if (a < 0.04f) return; // vanilla treats near-zero alpha as opaque
		g.text(Minecraft.getInstance().font, s, x, y, argb(rgb, a), shadow);
	}

	public static void textScaled(GuiGraphicsExtractor g, String s, int x, int y, float scale, int rgb, float a, boolean shadow) {
		if (a < 0.04f) return;
		var m = g.pose();
		m.pushMatrix();
		m.translate(x, y);
		m.scale(scale, scale);
		g.text(Minecraft.getInstance().font, s, 0, 0, argb(rgb, a), shadow);
		m.popMatrix();
	}
}
