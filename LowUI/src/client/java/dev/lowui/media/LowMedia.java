package dev.lowui.media;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lowui.LowConfig;
import dev.lowui.LowPaths;
import dev.lowui.LowUIClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** Owns the background decoder, the audio player and the GPU texture. Render-thread API. */
public final class LowMedia {
	private LowMedia() {}

	private static boolean started;
	private static boolean shuffled;
	private static Decoder decoder;
	private static AudioPlayer audio;
	private static Tex tex;
	private static Decoder texOwner;
	private static int texCounter;
	private static boolean hasFrame;
	private static boolean paused;
	private static boolean muted;
	private static String bgName = "";
	private static String error;
	private static String notice;
	private static long noticeStart;
	private static long noticeEnd;

	private static List<String> mediaCache = List.of();
	private static List<String> audioCache = List.of();
	private static long listNs;

	/** Set by the menu screens every frame; lets the drop handler know the menu is on screen. */
	private static volatile long lastMenuFrame;

	// ------------------------------------------------------------ texture holder

	private static final class Tex {
		final DynamicTexture dt;
		final Identifier id;
		final int w;
		final int h;

		Tex(DynamicTexture dt, Identifier id, int w, int h) {
			this.dt = dt;
			this.id = id;
			this.w = w;
			this.h = h;
		}

		static Tex create(int w, int h, int n) {
			try {
				DynamicTexture dt = Compat.newDynamicTexture("lowui_bg_" + n, w, h);
				Identifier id = Identifier.fromNamespaceAndPath(LowUIClient.ID, "bg_" + n);
				Minecraft.getInstance().getTextureManager().register(id, dt);
				Compat.tryLinear(dt);
				return new Tex(dt, id, w, h);
			} catch (Throwable t) {
				LowUIClient.LOG.error("Could not create video texture", t);
				return null;
			}
		}

		void write(ByteBuffer frame) {
			try {
				NativeImage img = Compat.pixels(dt);
				Compat.copy(frame, img, w, h);
				dt.upload();
			} catch (Throwable t) {
				LowUIClient.LOG.error("Could not upload frame", t);
			}
		}

		void release() {
			try {
				Minecraft.getInstance().getTextureManager().release(id);
			} catch (Throwable t) {
				LowUIClient.LOG.warn("Texture release failed", t);
			}
		}
	}

	// ------------------------------------------------------------ lifecycle

	public static void ensureStarted() {
		lastMenuFrame = System.nanoTime();
		if (started || !LowConfig.get().enabled) return;
		started = true;
		restartVideo();
		restartAudio();
	}

	public static boolean menuVisible() {
		return System.nanoTime() - lastMenuFrame < 600_000_000L;
	}

	public static void stop() {
		if (!started && decoder == null && audio == null && tex == null) return;
		if (decoder != null) decoder.stop();
		if (audio != null) audio.stop();
		decoder = null;
		audio = null;
		if (tex != null) tex.release();
		tex = null;
		texOwner = null;
		hasFrame = false;
		started = false;
		paused = false;
	}

	public static void reload() {
		LowPaths.rescanFfmpeg();
		invalidateLists();
		restartVideo();
		restartAudio();
	}

	public static void restartVideo() {
		LowConfig c = LowConfig.get();
		if (decoder != null) decoder.stop();
		decoder = null;
		error = null;

		Path ff = LowPaths.ffmpeg();
		if (ff == null) {
			error = "ffmpeg not found - put ffmpeg.exe in .minecraft/lowui/ffmpeg/";
			bgName = "";
			return;
		}
		String name = pickBackground(c);
		if (name == null) {
			bgName = "";
			return;
		}
		bgName = name;
		Decoder d = new Decoder(ff, LowPaths.MEDIA.resolve(name), c.maxHeight, c.fps);
		d.setPaused(paused);
		decoder = d;
		d.start();
	}

	public static void restartAudio() {
		LowConfig c = LowConfig.get();
		if (audio != null) audio.stop();
		audio = null;
		if (!c.audioEnabled) return;
		Path ff = LowPaths.ffmpeg();
		if (ff == null) return;

		Path src = null;
		if (!c.audio.isEmpty() && Files.isRegularFile(LowPaths.AUDIO.resolve(c.audio))) {
			src = LowPaths.AUDIO.resolve(c.audio);
		} else if (c.videoSound && !bgName.isEmpty()
				&& LowPaths.kindOf(bgName) == LowPaths.Kind.VIDEO
				&& !bgName.toLowerCase(Locale.ROOT).endsWith(".gif")) {
			src = LowPaths.MEDIA.resolve(bgName);
		}
		if (src == null) return;
		audio = new AudioPlayer(ff, src, c.volume);
		audio.setMuted(muted);
		audio.setPaused(paused);
		audio.start();
	}

	private static String pickBackground(LowConfig c) {
		List<String> files = mediaFiles();
		if (files.isEmpty()) return null;
		if (c.shuffleBackground && !shuffled) {
			shuffled = true;
			c.background = files.get(ThreadLocalRandom.current().nextInt(files.size()));
		}
		if (!c.background.isEmpty() && files.contains(c.background)) return c.background;
		return files.get(0);
	}

	// ------------------------------------------------------------ per-frame upload

	public static void updateTexture() {
		Decoder d = decoder;
		if (d == null) return;
		if (d.failed()) {
			error = "Could not decode " + bgName + " (is ffmpeg working?)";
			decoder = null;
			return;
		}
		if (d.width() <= 0) return; // still probing
		ByteBuffer frame = d.pollFrame();
		if (frame == null) return;

		if (texOwner != d) {
			Tex nt = Tex.create(d.width(), d.height(), ++texCounter);
			if (nt == null) {
				error = "Could not create texture";
				d.stop();
				decoder = null;
				return;
			}
			if (tex != null) tex.release();
			tex = nt;
			texOwner = d;
		}
		tex.write(frame);
		hasFrame = true;
	}

	public static boolean hasFrame() { return hasFrame && tex != null; }
	public static Identifier textureId() { return tex == null ? null : tex.id; }
	public static int texW() { return tex == null ? 0 : tex.w; }
	public static int texH() { return tex == null ? 0 : tex.h; }

	// ------------------------------------------------------------ selection / controls

	public static List<String> mediaFiles() {
		refreshLists();
		return mediaCache;
	}

	public static List<String> audioFiles() {
		refreshLists();
		return audioCache;
	}

	public static void invalidateLists() { listNs = 0; }

	private static void refreshLists() {
		long now = System.nanoTime();
		if (now - listNs < 1_500_000_000L && listNs != 0) return;
		listNs = now;
		mediaCache = LowPaths.list(LowPaths.MEDIA, LowPaths.Kind.IMAGE, LowPaths.Kind.VIDEO);
		audioCache = LowPaths.list(LowPaths.AUDIO, LowPaths.Kind.AUDIO);
	}

	public static String backgroundName() { return bgName.isEmpty() ? "None" : bgName; }

	public static String audioLabel() {
		LowConfig c = LowConfig.get();
		if (!c.audioEnabled) return "Off";
		if (!c.audio.isEmpty()) return c.audio;
		return c.videoSound ? "Video sound" : "None";
	}

	public static String selectedAudio() { return LowConfig.get().audio; }

	public static void selectBackground(String name) {
		LowConfig c = LowConfig.get();
		c.background = name;
		LowConfig.save();
		restartVideo();
		if (c.audio.isEmpty()) restartAudio();
	}

	public static void selectAudio(String nameOrEmpty) {
		LowConfig c = LowConfig.get();
		c.audio = nameOrEmpty == null ? "" : nameOrEmpty;
		if (!c.audio.isEmpty()) c.audioEnabled = true;
		LowConfig.save();
		restartAudio();
	}

	public static void cycleBackground(int dir) {
		List<String> l = mediaFiles();
		if (l.isEmpty()) return;
		int i = Math.max(0, l.indexOf(bgName));
		selectBackground(l.get(Math.floorMod(i + dir, l.size())));
	}

	public static void cycleAudio(int dir) {
		List<String> opts = new ArrayList<>();
		opts.add("");
		opts.addAll(audioFiles());
		int i = Math.max(0, opts.indexOf(LowConfig.get().audio));
		selectAudio(opts.get(Math.floorMod(i + dir, opts.size())));
	}

	public static void setVolume(int v) {
		LowConfig c = LowConfig.get();
		c.volume = Math.max(0, Math.min(100, v));
		LowConfig.save();
		if (audio != null) audio.setVolume(c.volume);
	}

	public static boolean paused() { return paused; }
	public static boolean muted() { return muted; }

	public static void togglePause() {
		paused = !paused;
		if (decoder != null) decoder.setPaused(paused);
		if (audio != null) audio.setPaused(paused);
	}

	public static void toggleMute() {
		muted = !muted;
		if (audio != null) audio.setMuted(muted);
	}

	// ------------------------------------------------------------ messages

	public static String error() { return error; }

	public static void addNotice(String s) {
		notice = s;
		noticeStart = System.nanoTime();
		noticeEnd = noticeStart + 4_000_000_000L;
	}

	public static String notice() { return System.nanoTime() < noticeEnd ? notice : null; }

	public static float noticeAlpha() {
		long now = System.nanoTime();
		if (now >= noticeEnd) return 0f;
		float in = Math.min(1f, (now - noticeStart) / 250_000_000f);
		float out = Math.min(1f, (noticeEnd - now) / 700_000_000f);
		return Math.min(in, out);
	}
}
