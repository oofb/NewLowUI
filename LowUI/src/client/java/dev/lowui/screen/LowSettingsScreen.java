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
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** Customize screen: four tabs, click the left half of a value for previous, the right half for next. */
public final class LowSettingsScreen extends Screen {
	private static final String[] TABS = {"Look", "Media", "Animation", "Tools"};
	private static final String[] ACC_NAMES = {"White", "Ice", "Mint", "Rose", "Gold", "Coral", "Violet", "Cyan", "Lime", "Orange"};
	private static final int[] ACC_RGB = {0xFFFFFF, 0x9FD8FF, 0x7CFFC4, 0xFF8FB8, 0xFFD166, 0xFF6B6B, 0xB69CFF, 0x4DE1FF, 0xB8F36B, 0xFF9F43};
	private static final int[] RES = {480, 720, 1080, 1440, 2160};
	private static final int[] FPS = {30, 60, 90, 120};

	private record Row(String label, Supplier<String> value, IntConsumer act) {}

	private final Screen parent;
	private final Kit kit = new Kit();
	private int tab;
	private long lastNs = System.nanoTime();
	private float time;
	private boolean prevDown, armed;

	public LowSettingsScreen(Screen parent) {
		super(Component.literal("LowUI Customize"));
		this.parent = parent;
	}

	@Override
	protected void init() { armed = false; }

	@Override
	public void onClose() { Minecraft.getInstance().setScreen(parent); }

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		LowConfig c = LowConfig.get();
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastNs) / 1e9f);
		lastNs = now;
		time += dt;
		int W = this.width;
		int H = this.height;
		int acc = c.accentRgb();

		DropHandler.install();
		LowMedia.ensureStarted();

		long win = GLFW.glfwGetCurrentContext();
		boolean down = win != 0L && GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		if (!down) armed = true;
		kit.click = down && !prevDown && armed;
		prevDown = down;
		kit.mx = mouseX;
		kit.my = mouseY;
		kit.acc = acc;
		kit.dt = dt;
		kit.spd = Math.max(0.25f, c.animSpeed / 100f);
		kit.shadow = c.textShadow;
		kit.flashOnPress = c.pressFlash;

		LowRender.background(g, W, H, 0f, 0f, 0f, 1f);
		Ui.fill(g, 0, 0, W, H, 0x000000, 0.62f);

		float in = c.intro ? Ui.easeOut(time / 0.35f) : 1f;
		int pw = Math.min(340, W - 20);
		int x0 = (W - pw) / 2;

		Ui.textScaled(g, "Customize", x0, 10, 2f, 0xFFFFFF, in, c.textShadow);
		Ui.fill(g, x0, 29, x0 + Math.round(60 * in), 31, acc, in);

		// tabs
		int tx = x0;
		for (int i = 0; i < TABS.length; i++) {
			boolean sel = i == tab;
			int w = kit.chipWidth(TABS[i]);
			if (kit.chip(g, "tab" + i, TABS[i], tx, 36, 16, in, true)) tab = i;
			if (sel) Ui.fill(g, tx, 36 + 16, tx + w, 36 + 17, acc, in);
			tx += w + 4;
		}

		// rows
		List<Row> rows = rows(c);
		int rh = 16;
		int y = 60;
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			float ap = c.intro ? Ui.easeOut((time - 0.05f * i) / 0.35f) : 1f;
			int ry = y + i * (rh + 2) + Math.round((1f - ap) * 8f);
			boolean over = ap > 0.9f && Ui.in(mouseX, mouseY, x0, ry, pw, rh);
			float hv = kit.anim("row" + tab + "_" + i, over ? 1f : 0f, 16f);

			Ui.fill(g, x0, ry, x0 + pw, ry + rh, 0x000000, 0.34f * ap);
			Ui.fill(g, x0, ry, x0 + pw, ry + rh, acc, 0.09f * hv * ap);
			Ui.fill(g, x0, ry + (rh - Math.round(rh * hv)) / 2, x0 + 2, ry + (rh + Math.round(rh * hv)) / 2, acc, ap);
			Ui.text(g, r.label(), x0 + 9 + Math.round(2 * hv), ry + 5, 0xE0E0E0, ap, c.textShadow);

			String val = r.value() == null ? "" : r.value().get();
			boolean action = r.value() == null;
			String shown = action ? "[ Open ]" : "< " + val + " >";
			int vw = Ui.width(shown);
			int vx = x0 + pw - 8 - vw;
			Ui.text(g, shown, vx, ry + 5, Ui.lerp(0xBDBDBD, acc, hv), ap, c.textShadow);

			if (over && kit.click) {
				kit.click = false;
				int dir = (!action && mouseX < vx + vw / 2) ? -1 : 1;
				r.act().accept(dir);
			}
		}

		// footer
		int fy = H - 24;
		if (kit.chip(g, "done", "Done", x0 + pw - kit.chipWidth("Done"), fy, 16, in, true)) onClose();
		String hint = "Tip: drop GIF / MP4 / PNG / audio files onto the window";
		Ui.text(g, hint, x0, fy + 5, 0x7A7A7A, in, c.textShadow);
	}

	// ------------------------------------------------------------------ rows

	private List<Row> rows(LowConfig c) {
		List<Row> r = new ArrayList<>();
		switch (tab) {
			case 0 -> {
				r.add(new Row("Menu position", () -> name(c.menuAlign), d -> { c.menuAlign = cycle(LowConfig.Align.values(), c.menuAlign, d); LowConfig.save(); }));
				r.add(new Row("Button style", () -> name(c.buttonStyle), d -> { c.buttonStyle = cycle(LowConfig.ButtonStyle.values(), c.buttonStyle, d); LowConfig.save(); }));
				r.add(new Row("Accent color", () -> accentName(c), d -> {
					int i = accentIndex(c);
					int next = Math.floorMod((i < 0 ? 0 : i) + d, ACC_RGB.length);
					c.accent = String.format(Locale.ROOT, "%06X", ACC_RGB[next]);
					LowConfig.save();
				}));
				r.add(new Row("Background dim", () -> c.dim + "%", d -> { c.dim = clamp(c.dim + 5 * d, 0, 80); LowConfig.save(); }));
				r.add(new Row("Show logo", () -> onOff(c.showLogo), d -> { c.showLogo = !c.showLogo; LowConfig.save(); }));
				r.add(new Row("Text shadow", () -> onOff(c.textShadow), d -> { c.textShadow = !c.textShadow; LowConfig.save(); }));
				r.add(new Row("Menu visibility", () -> c.menuEdgeOnly ? "Left edge" : "Always", d -> { c.menuEdgeOnly = !c.menuEdgeOnly; LowConfig.save(); }));
			}
			case 1 -> {
				r.add(new Row("Background", LowMedia::backgroundName, LowMedia::cycleBackground));
				r.add(new Row("Scale mode", () -> name(c.scaleMode), d -> { c.scaleMode = cycle(LowConfig.ScaleMode.values(), c.scaleMode, d); LowConfig.save(); }));
				r.add(new Row("Max resolution", () -> c.maxHeight + "p", d -> {
					c.maxHeight = cycleInt(RES, c.maxHeight, d);
					LowConfig.save();
					LowMedia.restartVideo();
				}));
				r.add(new Row("Max FPS", () -> String.valueOf(c.fps), d -> {
					c.fps = cycleInt(FPS, c.fps, d);
					LowConfig.save();
					LowMedia.restartVideo();
				}));
				r.add(new Row("Random background", () -> onOff(c.shuffleBackground), d -> { c.shuffleBackground = !c.shuffleBackground; LowConfig.save(); }));
				r.add(new Row("Audio file", LowMedia::audioLabel, LowMedia::cycleAudio));
				r.add(new Row("Audio", () -> onOff(c.audioEnabled), d -> { c.audioEnabled = !c.audioEnabled; LowConfig.save(); LowMedia.restartAudio(); }));
				r.add(new Row("Volume", () -> c.volume + "%", d -> LowMedia.setVolume(c.volume + 5 * d)));
				r.add(new Row("Video's own sound", () -> onOff(c.videoSound), d -> { c.videoSound = !c.videoSound; LowConfig.save(); LowMedia.restartAudio(); }));
			}
			case 2 -> {
				r.add(new Row("Animation speed", () -> c.animSpeed + "%", d -> { c.animSpeed = clamp(c.animSpeed + 25 * d, 25, 300); LowConfig.save(); }));
				r.add(new Row("Parallax", () -> c.parallax + "%", d -> { c.parallax = clamp(c.parallax + 25 * d, 0, 200); LowConfig.save(); }));
				r.add(new Row("Edge panels", () -> onOff(c.edgePanels), d -> { c.edgePanels = !c.edgePanels; LowConfig.save(); }));
				r.add(new Row("Intro animation", () -> onOff(c.intro), d -> { c.intro = !c.intro; LowConfig.save(); }));
				r.add(new Row("Press flash", () -> onOff(c.pressFlash), d -> { c.pressFlash = !c.pressFlash; LowConfig.save(); }));
			}
			default -> {
				r.add(new Row("ffmpeg", () -> LowPaths.ffmpeg() != null ? "found" : "missing", d -> { LowPaths.rescanFfmpeg(); LowMedia.reload(); }));
				r.add(new Row("Open media folder", null, d -> LowPaths.open(LowPaths.MEDIA)));
				r.add(new Row("Open audio folder", null, d -> LowPaths.open(LowPaths.AUDIO)));
				r.add(new Row("Open ffmpeg folder", null, d -> LowPaths.open(LowPaths.FFMPEG_DIR)));
				r.add(new Row("Reload media + ffmpeg", null, d -> { LowMedia.reload(); LowMedia.addNotice("Reloaded media"); }));
				r.add(new Row("Reset all settings", null, d -> { LowConfig.reset(); LowMedia.reload(); LowMedia.addNotice("Settings reset"); }));
			}
		}
		return r;
	}

	// ------------------------------------------------------------------ helpers

	private static String onOff(boolean b) { return b ? "On" : "Off"; }

	private static String name(Enum<?> e) {
		String s = e.name().toLowerCase(Locale.ROOT);
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

	private static <T> T cycle(T[] vals, T cur, int dir) {
		int i = 0;
		for (int k = 0; k < vals.length; k++) if (vals[k] == cur) i = k;
		return vals[Math.floorMod(i + dir, vals.length)];
	}

	private static int cycleInt(int[] vals, int cur, int dir) {
		int best = 0;
		int bestDiff = Integer.MAX_VALUE;
		for (int i = 0; i < vals.length; i++) {
			int d = Math.abs(vals[i] - cur);
			if (d < bestDiff) {
				bestDiff = d;
				best = i;
			}
		}
		return vals[Math.floorMod(best + dir, vals.length)];
	}

	private static int accentIndex(LowConfig c) {
		int rgb = c.accentRgb();
		for (int i = 0; i < ACC_RGB.length; i++) if (ACC_RGB[i] == rgb) return i;
		return -1;
	}

	private static String accentName(LowConfig c) {
		int i = accentIndex(c);
		return i >= 0 ? ACC_NAMES[i] : "#" + String.format(Locale.ROOT, "%06X", c.accentRgb());
	}
}
