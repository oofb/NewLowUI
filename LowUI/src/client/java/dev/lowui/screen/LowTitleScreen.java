package dev.lowui.screen;

import dev.lowui.LowConfig;
import dev.lowui.LowPaths;
import dev.lowui.media.DropHandler;
import dev.lowui.media.LowMedia;
import dev.lowui.ui.Kit;
import dev.lowui.ui.LowRender;
import dev.lowui.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** The LowUI main menu: live background, minimal menu, hover-animated buttons and four edge panels. */
public final class LowTitleScreen extends Screen {
	private static final int ITEM_W = 148;
	private static final int ITEM_H = 20;
	private static final int ITEM_GAP = 4;

	private static final class Item {
		final String label;
		final Runnable run;
		float hover;
		float press;

		Item(String label, Runnable run) {
			this.label = label;
			this.run = run;
		}
	}

	private final List<Item> items = new ArrayList<>();
	private final Kit kit = new Kit();

	private long lastNs = System.nanoTime();
	private float time;
	private float px, py, bgFade;
	private float topOpen, botOpen, rightOpen, leftOpen;
	private boolean prevDown, armed;
	private Item pending;
	private float pendingAt;

	// frame context
	private LowConfig cfg;
	private int W, H, acc;

	public LowTitleScreen() {
		super(Component.literal("LowUI"));
		Minecraft mc = Minecraft.getInstance();
		items.add(new Item("Singleplayer", () -> mc.setScreen(new SelectWorldScreen(this))));
		items.add(new Item("Multiplayer", () -> mc.setScreen(new JoinMultiplayerScreen(this))));
		items.add(new Item("Options", () -> mc.setScreen(new OptionsScreen(this, mc.options))));
		items.add(new Item("Customize", () -> mc.setScreen(new LowSettingsScreen(this))));
		items.add(new Item("Quit", mc::stop));
	}

	@Override
	public boolean shouldCloseOnEsc() { return false; }

	@Override
	protected void init() {
		armed = false; // ignore a click that is still held from the previous screen
		time = 0f;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		cfg = LowConfig.get();
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastNs) / 1e9f);
		lastNs = now;
		time += dt;
		float spd = Math.max(0.25f, cfg.animSpeed / 100f);
		W = this.width;
		H = this.height;
		acc = cfg.accentRgb();

		DropHandler.install();
		LowMedia.ensureStarted();

		// --- mouse click (polled, so no input-API signatures are needed)
		long win = GLFW.glfwGetCurrentContext();
		boolean down = win != 0L && GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		if (!down) armed = true;
		boolean click = down && !prevDown && armed;
		prevDown = down;

		kit.mx = mouseX;
		kit.my = mouseY;
		kit.acc = acc;
		kit.click = click;
		kit.dt = dt;
		kit.spd = spd;
		kit.shadow = cfg.textShadow;
		kit.flashOnPress = cfg.pressFlash;

		// --- edge panel state
		boolean edges = cfg.edgePanels;
		float rate = 14f * spd;
		boolean wantTop = edges && mouseY <= (topOpen > 0.02f ? 26 : 12);
		boolean wantBot = edges && mouseY >= H - (botOpen > 0.02f ? 36 : 12);
		boolean wantRight = edges && mouseX >= W - (rightOpen > 0.02f ? 142 : 12);
		boolean wantLeft = mouseX <= (leftOpen > 0.02f ? ITEM_W + 70 : 12);
		topOpen = Ui.approach(topOpen, wantTop ? 1f : 0f, dt, rate);
		botOpen = Ui.approach(botOpen, wantBot ? 1f : 0f, dt, rate);
		rightOpen = Ui.approach(rightOpen, wantRight ? 1f : 0f, dt, rate);
		leftOpen = Ui.approach(leftOpen, wantLeft ? 1f : 0f, dt, rate);

		// --- parallax
		float maxPx = 14f * cfg.parallax / 100f;
		float nx = (mouseX / (float) Math.max(1, W) - 0.5f) * 2f;
		float ny = (mouseY / (float) Math.max(1, H) - 0.5f) * 2f;
		px = Ui.approach(px, -nx * maxPx, dt, 3.5f * spd);
		py = Ui.approach(py, -ny * maxPx, dt, 3.5f * spd);
		bgFade = Ui.approach(bgFade, LowMedia.hasFrame() ? 1f : 0f, dt, 2.2f);

		// --- draw
		LowRender.background(g, W, H, px, py, maxPx, bgFade);
		shade(g);
		menu(g);
		edgeGlow(g, mouseX, mouseY);
		rightPanel(g);
		topBar(g);
		bottomBar(g);
		overlayText(g);

		if (pending != null && time >= pendingAt) {
			Item p = pending;
			pending = null;
			p.run.run();
		}
	}

	// ------------------------------------------------------------------ shading

	private void shade(GuiGraphicsExtractor g) {
		Ui.fill(g, 0, 0, W, H, 0x000000, cfg.dim / 100f);
		int strips = 28;
		int span = 300;
		for (int i = 0; i < strips; i++) {
			float t = 1f - i / (float) strips;
			float a = 0.55f * t * t;
			int x1 = i * span / strips;
			int x2 = (i + 1) * span / strips;
			switch (cfg.menuAlign) {
				case LEFT -> Ui.fill(g, x1, 0, x2, H, 0x000000, a);
				case RIGHT -> Ui.fill(g, W - x2, 0, W - x1, H, 0x000000, a);
				case CENTER -> { }
			}
		}
		if (cfg.menuAlign == LowConfig.Align.CENTER) Ui.fill(g, 0, 0, W, H, 0x000000, 0.18f);
	}

	// ------------------------------------------------------------------ menu

	private void menu(GuiGraphicsExtractor g) {
		int n = items.size();
		int totalH = n * ITEM_H + (n - 1) * ITEM_GAP;
		int baseX = switch (cfg.menuAlign) {
			case LEFT -> 40;
			case CENTER -> (W - ITEM_W) / 2;
			case RIGHT -> W - 40 - ITEM_W;
		};
		int baseY = (H - totalH) / 2 + (cfg.showLogo ? 18 : 0);
		float vis = cfg.menuEdgeOnly ? Ui.easeOut(leftOpen) : 1f;

		if (cfg.showLogo) logo(g, baseX, baseY - 52, vis);

		for (int i = 0; i < n; i++) {
			Item it = items.get(i);
			float ap = cfg.intro ? Ui.easeOut((time - 0.12f - 0.07f * i) / 0.5f) : 1f;
			float a = ap * vis;

			int x = baseX;
			int y = baseY + i * (ITEM_H + ITEM_GAP);
			switch (cfg.menuAlign) {
				case LEFT -> x += Math.round(-(1f - ap) * 30f - (1f - vis) * (ITEM_W + 60));
				case RIGHT -> x += Math.round((1f - ap) * 30f + (1f - vis) * (ITEM_W + 60));
				case CENTER -> y += Math.round((1f - ap) * 12f);
			}

			boolean over = a > 0.85f && pending == null && Ui.in(kit.mx, kit.my, x, y, ITEM_W, ITEM_H);
			it.hover = Ui.approach(it.hover, over ? 1f : 0f, kit.dt, 16f * kit.spd);
			it.press = Ui.approach(it.press, 0f, kit.dt, 6f * kit.spd);
			if (over && kit.click) {
				kit.click = false;
				it.press = 1f;
				pending = it;
				pendingAt = time + (cfg.pressFlash ? 0.14f : 0f);
			}
			drawItem(g, it, x, y, a);
		}
	}

	private void drawItem(GuiGraphicsExtractor g, Item it, int x, int y, float a) {
		float e = it.hover;
		int tw = Ui.width(it.label);
		boolean right = cfg.menuAlign == LowConfig.Align.RIGHT;
		boolean center = cfg.menuAlign == LowConfig.Align.CENTER;
		int shift = center ? 0 : Math.round(6f * e) * (right ? -1 : 1);
		int tx = switch (cfg.menuAlign) {
			case LEFT -> x + 12;
			case CENTER -> x + (ITEM_W - tw) / 2;
			case RIGHT -> x + ITEM_W - 12 - tw;
		};
		int ty = y + (ITEM_H - 8) / 2 + 1;
		int col = Ui.lerp(0xDDDDDD, acc, e);

		switch (cfg.buttonStyle) {
			case BAR -> {
				Ui.fill(g, x, y, x + ITEM_W, y + ITEM_H, 0x000000, 0.30f * a);
				Ui.fill(g, x, y, x + ITEM_W, y + ITEM_H, acc, 0.10f * e * a);
				int bh = Math.round(ITEM_H * e);
				int by = y + (ITEM_H - bh) / 2;
				if (right) Ui.fill(g, x + ITEM_W - 2, by, x + ITEM_W, by + bh, acc, a);
				else Ui.fill(g, x, by, x + 2, by + bh, acc, a);
			}
			case BOX -> {
				Ui.fill(g, x, y, x + ITEM_W, y + ITEM_H, 0x000000, 0.38f * a);
				Ui.fill(g, x, y, x + ITEM_W, y + ITEM_H, acc, 0.16f * e * a);
				Ui.outline(g, x, y, ITEM_W, ITEM_H, Ui.lerp(0xFFFFFF, acc, e), (0.22f + 0.6f * e) * a);
			}
			case UNDERLINE -> {
				int uw = Math.round(tw * e);
				int ux = center ? tx + (tw - uw) / 2 : (right ? tx + tw - uw : tx);
				Ui.fill(g, ux, y + ITEM_H - 3, ux + uw, y + ITEM_H - 2, acc, a);
			}
			case MINIMAL -> { }
		}
		Ui.text(g, it.label, tx + shift, ty, col, a * (0.82f + 0.18f * e), cfg.textShadow);
		if (cfg.pressFlash) Ui.fill(g, x, y, x + ITEM_W, y + ITEM_H, 0xFFFFFF, 0.30f * it.press * a);
	}

	private void logo(GuiGraphicsExtractor g, int x, int y, float vis) {
		float ap = cfg.intro ? Ui.easeOut(time / 0.6f) : 1f;
		float a = ap * vis;
		String t = cfg.logoText;
		float sc = 3f;
		int tw = Math.round(Ui.width(t) * sc);
		int tx = switch (cfg.menuAlign) {
			case LEFT -> x;
			case CENTER -> x + (ITEM_W - tw) / 2;
			case RIGHT -> x + ITEM_W - tw;
		};
		Ui.textScaled(g, t, tx, y, sc, 0xFFFFFF, a, cfg.textShadow);
		int lw = Math.round(tw * ap);
		int lx = cfg.menuAlign == LowConfig.Align.RIGHT ? tx + tw - lw : (cfg.menuAlign == LowConfig.Align.CENTER ? tx + (tw - lw) / 2 : tx);
		int ly = y + Math.round(8 * sc) + 5;
		Ui.fill(g, lx, ly, lx + lw, ly + 2, acc, a);
	}

	// ------------------------------------------------------------------ edge hints

	private void edgeGlow(GuiGraphicsExtractor g, int mx, int my) {
		if (!cfg.edgePanels && !cfg.menuEdgeOnly) return;
		float pT = Ui.clamp01(1f - my / 70f);
		float pB = Ui.clamp01(1f - (H - my) / 70f);
		float pL = Ui.clamp01(1f - mx / 70f);
		float pR = Ui.clamp01(1f - (W - mx) / 70f);
		int lenX = Math.round(W * 0.24f);
		int lenY = Math.round(H * 0.24f);

		if (cfg.edgePanels) {
			float aT = pT * (1f - topOpen);
			float aB = pB * (1f - botOpen);
			float aR = pR * (1f - rightOpen);
			g.fillGradient(0, 0, W, 16, Ui.argb(acc, 0.16f * aT), Ui.argb(acc, 0f));
			g.fillGradient(0, H - 16, W, H, Ui.argb(acc, 0f), Ui.argb(acc, 0.16f * aB));
			Ui.fill(g, (W - lenX) / 2, 0, (W + lenX) / 2, 1, acc, 0.7f * aT);
			Ui.fill(g, (W - lenX) / 2, H - 1, (W + lenX) / 2, H, acc, 0.7f * aB);
			Ui.fill(g, W - 1, (H - lenY) / 2, W, (H + lenY) / 2, acc, 0.7f * aR);
			for (int i = 1; i <= 4; i++) Ui.fill(g, W - 1 - i * 2, (H - lenY) / 2, W - i * 2, (H + lenY) / 2, acc, 0.10f * aR / i);
		}
		if (cfg.menuEdgeOnly) {
			float aL = pL * (1f - leftOpen);
			Ui.fill(g, 0, (H - lenY) / 2, 1, (H + lenY) / 2, acc, 0.7f * aL);
			for (int i = 1; i <= 4; i++) Ui.fill(g, i * 2 - 1, (H - lenY) / 2, i * 2 + 1, (H + lenY) / 2, acc, 0.10f * aL / i);
		}
	}

	// ------------------------------------------------------------------ top bar

	private void topBar(GuiGraphicsExtractor g) {
		float e = Ui.easeOut(topOpen);
		if (e < 0.01f) return;
		int h = 22;
		int y0 = -Math.round((1f - e) * h);
		Ui.fill(g, 0, y0, W, y0 + h, 0x000000, 0.62f * e);
		Ui.fill(g, 0, y0 + h - 1, W, y0 + h, acc, 0.35f * e);
		Ui.text(g, cfg.logoText, 10, y0 + 8, acc, e, cfg.textShadow);

		String[] labels = {"Customize", "Media Folder", "Audio Folder", "Reload"};
		int x = W - 8;
		for (int i = labels.length - 1; i >= 0; i--) {
			x -= kit.chipWidth(labels[i]);
			if (kit.chip(g, "top" + i, labels[i], x, y0 + 3, 16, e, true)) topAction(i);
			x -= 4;
		}
	}

	private void topAction(int i) {
		Minecraft mc = Minecraft.getInstance();
		switch (i) {
			case 0 -> mc.setScreen(new LowSettingsScreen(this));
			case 1 -> LowPaths.open(LowPaths.MEDIA);
			case 2 -> LowPaths.open(LowPaths.AUDIO);
			case 3 -> {
				LowMedia.reload();
				LowMedia.addNotice("Reloaded media");
			}
		}
	}

	// ------------------------------------------------------------------ bottom bar (media controls)

	private int cx;

	private void bottomBar(GuiGraphicsExtractor g) {
		float e = Ui.easeOut(botOpen);
		if (e < 0.01f) return;
		int h = 26;
		int y0 = H - Math.round(h * e);
		Ui.fill(g, 0, y0, W, H, 0x000000, 0.62f * e);
		Ui.fill(g, 0, y0, W, y0 + 1, acc, 0.35f * e);
		int y = y0 + 5;
		cx = 10;

		label(g, "BG", y, e);
		if (cchip(g, "bgp", "<", y, e)) LowMedia.cycleBackground(-1);
		label(g, Ui.ellipsize(LowMedia.backgroundName(), 18), y, e, 0xFFFFFF);
		if (cchip(g, "bgn", ">", y, e)) LowMedia.cycleBackground(1);
		cx += 8;
		if (cchip(g, "pause", LowMedia.paused() ? "Play" : "Pause", y, e)) LowMedia.togglePause();
		cx += 14;

		label(g, "AUDIO", y, e);
		if (cchip(g, "aup", "<", y, e)) LowMedia.cycleAudio(-1);
		label(g, Ui.ellipsize(LowMedia.audioLabel(), 18), y, e, 0xFFFFFF);
		if (cchip(g, "aun", ">", y, e)) LowMedia.cycleAudio(1);
		cx += 8;
		if (cchip(g, "vm", "-", y, e)) LowMedia.setVolume(cfg.volume - 5);
		label(g, cfg.volume + "%", y, e, 0xFFFFFF);
		if (cchip(g, "vp", "+", y, e)) LowMedia.setVolume(cfg.volume + 5);
		if (cchip(g, "mute", LowMedia.muted() ? "Unmute" : "Mute", y, e)) LowMedia.toggleMute();
	}

	private void label(GuiGraphicsExtractor g, String s, int y, float e) { label(g, s, y, e, 0x9A9A9A); }

	private void label(GuiGraphicsExtractor g, String s, int y, float e, int rgb) {
		Ui.text(g, s, cx, y + 5, rgb, e, cfg.textShadow);
		cx += Ui.width(s) + 6;
	}

	private boolean cchip(GuiGraphicsExtractor g, String key, String s, int y, float e) {
		boolean r = kit.chip(g, key, s, cx, y, 16, e, true);
		cx += kit.chipWidth(s) + 3;
		return r;
	}

	// ------------------------------------------------------------------ right panel (media library)

	private void rightPanel(GuiGraphicsExtractor g) {
		float e = Ui.easeOut(rightOpen);
		if (e < 0.01f) return;
		int pw = 138;
		int x0 = W - Math.round(pw * e);
		Ui.fill(g, x0, 0, W, H, 0x000000, 0.62f * e);
		Ui.fill(g, x0, 0, x0 + 1, H, acc, 0.35f * e);

		List<String> media = LowMedia.mediaFiles();
		List<String> audioFiles = LowMedia.audioFiles();
		List<String> audioOpts = new ArrayList<>();
		audioOpts.add("None");
		audioOpts.addAll(audioFiles);

		int rowH = 12;
		int top = 30;
		int bottom = H - 36;
		int perList = Math.max(2, ((bottom - top) - 2 * 14) / (2 * rowH));

		int y = top;
		Ui.text(g, "BACKGROUNDS", x0 + 8, y, 0x9A9A9A, e, cfg.textShadow);
		y += 12;
		y = list(g, media, LowMedia.backgroundName(), x0, y, pw, perList, rowH, e, "m", false);
		y += 6;
		Ui.text(g, "AUDIO", x0 + 8, y, 0x9A9A9A, e, cfg.textShadow);
		y += 12;
		String curAudio = cfg.audio.isEmpty() ? "None" : cfg.audio;
		list(g, audioOpts, curAudio, x0, y, pw, perList, rowH, e, "a", true);

		Ui.text(g, "Drop files anywhere", x0 + 8, H - 44, 0x7A7A7A, e, cfg.textShadow);
	}

	private int list(GuiGraphicsExtractor g, List<String> names, String selected, int x0, int y, int pw,
					 int rows, int rowH, float e, String key, boolean audio) {
		if (names.isEmpty()) {
			Ui.text(g, "(empty)", x0 + 8, y, 0x707070, e, cfg.textShadow);
			return y + rowH * 2;
		}
		int sel = Math.max(0, names.indexOf(selected));
		int start = Math.max(0, Math.min(sel - rows + 1, Math.max(0, names.size() - rows)));
		for (int i = 0; i < rows; i++) {
			int idx = start + i;
			int ry = y + i * rowH;
			if (idx >= names.size()) continue;
			String name = names.get(idx);
			boolean isSel = idx == sel;
			boolean over = e > 0.7f && Ui.in(kit.mx, kit.my, x0 + 2, ry, pw - 4, rowH);
			float hv = kit.anim("r" + key + idx, over ? 1f : 0f, 16f);
			Ui.fill(g, x0 + 2, ry, x0 + pw - 2, ry + rowH, acc, 0.14f * hv * e);
			if (isSel) Ui.fill(g, x0 + 2, ry + 1, x0 + 4, ry + rowH - 1, acc, e);
			int col = isSel ? acc : Ui.lerp(0xCFCFCF, 0xFFFFFF, hv);
			Ui.text(g, Ui.ellipsize(name, 17), x0 + 8 + Math.round(2 * hv), ry + 2, col, e, cfg.textShadow);
			if (over && kit.click) {
				kit.click = false;
				if (audio) LowMedia.selectAudio(idx == 0 ? "" : name);
				else LowMedia.selectBackground(name);
			}
		}
		return y + rows * rowH;
	}

	// ------------------------------------------------------------------ messages

	private void overlayText(GuiGraphicsExtractor g) {
		String note = LowMedia.notice();
		float na = LowMedia.noticeAlpha();
		if (note != null && na > 0f) {
			int w = Ui.width(note) + 16;
			int x = (W - w) / 2;
			int y = 30 + Math.round((1f - na) * -6f);
			Ui.fill(g, x, y, x + w, y + 16, 0x000000, 0.6f * na);
			Ui.fill(g, x, y + 15, x + w, y + 16, acc, 0.8f * na);
			Ui.text(g, note, x + 8, y + 4, 0xFFFFFF, na, cfg.textShadow);
		}

		String hint = null;
		int hintCol = 0xFFFFFF;
		if (LowMedia.error() != null) {
			hint = LowMedia.error();
			hintCol = 0xFF8A8A;
		} else if (LowMedia.mediaFiles().isEmpty()) {
			hint = "Drop a GIF, MP4 or PNG onto the window (audio files too)";
		}
		if (hint != null) {
			float a = (1f - Ui.easeOut(botOpen)) * (0.65f + 0.2f * (float) Math.sin(time * 2.2f));
			Ui.text(g, hint, (W - Ui.width(hint)) / 2, H - 16, hintCol, a, cfg.textShadow);
		}
	}
}
