package dev.lowui.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.HashMap;
import java.util.Map;

/** Per-screen interaction context: mouse, click edge, timing and animated hover state for small buttons. */
public final class Kit {
	public int mx, my, acc;
	public boolean click;
	public boolean shadow = true;
	public boolean flashOnPress = true;
	public float dt = 0.016f, spd = 1f;

	private final Map<String, Float> hov = new HashMap<>();
	private final Map<String, Float> flash = new HashMap<>();

	public float anim(String key, float target, float rate) {
		float v = Ui.approach(hov.getOrDefault(key, 0f), target, dt, rate * spd);
		hov.put(key, v);
		return v;
	}

	public int chipWidth(String label) { return Ui.width(label) + 12; }

	/** Small text button. Returns true on the frame it is clicked. */
	public boolean chip(GuiGraphicsExtractor g, String key, String label, int x, int y, int h, float alpha, boolean enabled) {
		int w = chipWidth(label);
		boolean over = enabled && alpha > 0.6f && Ui.in(mx, my, x, y, w, h);
		float e = anim(key, over ? 1f : 0f, 16f);
		float f = Ui.approach(flash.getOrDefault(key, 0f), 0f, dt, 7f * spd);
		flash.put(key, f);

		Ui.fill(g, x, y, x + w, y + h, acc, 0.20f * e * alpha);
		if (flashOnPress) Ui.fill(g, x, y, x + w, y + h, 0xFFFFFF, 0.28f * f * alpha);
		int col = Ui.lerp(enabled ? 0xE4E4E4 : 0x808080, acc, e);
		Ui.text(g, label, x + 6, y + (h - 8) / 2 + 1, col, alpha * (0.78f + 0.22f * e), shadow);
		Ui.fill(g, x + 6, y + h - 2, x + 6 + Math.round((w - 12) * e), y + h - 1, acc, alpha);

		if (over && click) {
			click = false;
			flash.put(key, 1f);
			return true;
		}
		return false;
	}
}
