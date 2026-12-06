package dev.lowui.ui;

import dev.lowui.LowConfig;
import dev.lowui.media.LowMedia;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Draws the live background (video / gif / image) with smooth sub-pixel parallax. */
public final class LowRender {
	private LowRender() {}

	/**
	 * @param offX   parallax offset in GUI units
	 * @param offY   parallax offset in GUI units
	 * @param maxPx  largest offset that can occur (used to zoom just enough to hide the edges)
	 * @param fade   0..1 fade-in of the media over black
	 */
	public static void background(GuiGraphicsExtractor g, int W, int H, float offX, float offY, float maxPx, float fade) {
		LowMedia.updateTexture();
		g.fill(0, 0, W, H, 0xFF000000);

		Identifier id = LowMedia.textureId();
		if (id == null || !LowMedia.hasFrame()) {
			g.fillGradient(0, 0, W, H, 0xFF14161B, 0xFF050506);
			return;
		}
		int tw = LowMedia.texW();
		int th = LowMedia.texH();
		boolean cover = LowConfig.get().scaleMode == LowConfig.ScaleMode.COVER;
		float s = cover ? Math.max(W / (float) tw, H / (float) th) : Math.min(W / (float) tw, H / (float) th);
		if (cover && maxPx > 0f) s *= Math.max((W + 2f * maxPx) / W, (H + 2f * maxPx) / H);

		float x = (W - tw * s) / 2f + offX;
		float y = (H - th * s) / 2f + offY;

		var m = g.pose();
		m.pushMatrix();
		m.translate(x, y);
		m.scale(s, s);
		g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0, 0, tw, th, tw, th, tw, th);
		m.popMatrix();

		if (fade < 0.999f) Ui.fill(g, 0, 0, W, H, 0x000000, 1f - fade);
	}
}
