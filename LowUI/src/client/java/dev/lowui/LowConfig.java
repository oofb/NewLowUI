package dev.lowui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;

/** config.json in .minecraft/lowui/. Edit in-game (Customize) or by hand. */
public final class LowConfig {
	public enum Align { LEFT, CENTER, RIGHT }
	public enum ButtonStyle { BAR, BOX, UNDERLINE, MINIMAL }
	public enum ScaleMode { COVER, CONTAIN }

	// ---- look
	public boolean enabled = true;
	public Align menuAlign = Align.LEFT;
	public ButtonStyle buttonStyle = ButtonStyle.BAR;
	public String accent = "FFFFFF";       // hex RGB, any value works here
	public int dim = 25;                    // background darkening, 0..80 %
	public boolean showLogo = true;
	public String logoText = "LowUI";       // edit by hand in this file
	public boolean textShadow = true;
	public boolean menuEdgeOnly = false;    // menu slides in when the mouse hits the left edge

	// ---- media
	public String background = "";          // file name inside lowui/media ("" = first / random)
	public boolean shuffleBackground = false;
	public ScaleMode scaleMode = ScaleMode.COVER;
	public int maxHeight = 1080;            // decode resolution cap: 480 / 720 / 1080 / 1440 / 2160
	public int fps = 60;                    // decode fps cap: 30 / 60 / 90 / 120
	public String audio = "";               // file name inside lowui/audio ("" = none)
	public boolean audioEnabled = true;
	public boolean videoSound = true;       // play the video's own sound if no audio file is chosen
	public int volume = 60;                 // 0..100

	// ---- animation
	public int animSpeed = 100;             // 25..300 %
	public int parallax = 100;              // 0..200 %
	public boolean edgePanels = true;       // top / bottom / right hover panels
	public boolean intro = true;
	public boolean pressFlash = true;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static LowConfig instance = new LowConfig();

	public static LowConfig get() { return instance; }

	public int accentRgb() {
		try {
			return Integer.parseInt(accent.replace("#", "").trim(), 16) & 0xFFFFFF;
		} catch (Exception e) {
			return 0xFFFFFF;
		}
	}

	public static void load() {
		try {
			if (Files.exists(LowPaths.CONFIG)) {
				try (Reader r = Files.newBufferedReader(LowPaths.CONFIG)) {
					LowConfig c = GSON.fromJson(r, LowConfig.class);
					if (c != null) instance = c;
				}
			}
		} catch (Exception e) {
			LowUIClient.LOG.warn("config.json unreadable, using defaults", e);
			instance = new LowConfig();
		}
		instance.sanitize();
		save();
	}

	public static void save() {
		try (Writer w = Files.newBufferedWriter(LowPaths.CONFIG)) {
			GSON.toJson(instance, w);
		} catch (IOException e) {
			LowUIClient.LOG.warn("Could not save config", e);
		}
	}

	public static void reset() {
		instance = new LowConfig();
		save();
	}

	private void sanitize() {
		if (menuAlign == null) menuAlign = Align.LEFT;
		if (buttonStyle == null) buttonStyle = ButtonStyle.BAR;
		if (scaleMode == null) scaleMode = ScaleMode.COVER;
		if (accent == null) accent = "FFFFFF";
		if (logoText == null) logoText = "LowUI";
		if (background == null) background = "";
		if (audio == null) audio = "";
		dim = Math.max(0, Math.min(80, dim));
		volume = Math.max(0, Math.min(100, volume));
		animSpeed = Math.max(25, Math.min(300, animSpeed));
		parallax = Math.max(0, Math.min(200, parallax));
		maxHeight = Math.max(240, Math.min(4320, maxHeight));
		fps = Math.max(10, Math.min(240, fps));
	}
}
