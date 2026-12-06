package dev.lowui;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** All folders LowUI uses + ffmpeg discovery. Everything lives in .minecraft/lowui/ */
public final class LowPaths {
	private LowPaths() {}

	public static Path ROOT;
	public static Path MEDIA;
	public static Path AUDIO;
	public static Path FFMPEG_DIR;
	public static Path CONFIG;

	public enum Kind { IMAGE, VIDEO, AUDIO, NONE }

	private static Path ffmpegCache;
	private static boolean ffmpegChecked;

	public static void init() {
		ROOT = FabricLoader.getInstance().getGameDir().resolve("lowui");
		MEDIA = ROOT.resolve("media");
		AUDIO = ROOT.resolve("audio");
		FFMPEG_DIR = ROOT.resolve("ffmpeg");
		CONFIG = ROOT.resolve("config.json");
		try {
			Files.createDirectories(MEDIA);
			Files.createDirectories(AUDIO);
			Files.createDirectories(FFMPEG_DIR);
		} catch (IOException e) {
			LowUIClient.LOG.error("Could not create LowUI folders", e);
		}
	}

	public static Kind kindOf(String fileName) {
		String n = fileName.toLowerCase(Locale.ROOT);
		int dot = n.lastIndexOf('.');
		if (dot < 0) return Kind.NONE;
		switch (n.substring(dot + 1)) {
			case "png", "jpg", "jpeg", "webp", "bmp":
				return Kind.IMAGE;
			case "gif", "mp4", "webm", "mkv", "mov", "avi", "m4v", "ogv":
				return Kind.VIDEO;
			case "mp3", "ogg", "wav", "flac", "m4a", "aac", "opus", "wma":
				return Kind.AUDIO;
			default:
				return Kind.NONE;
		}
	}

	/** Sorted file names in a folder that match one of the kinds. */
	public static List<String> list(Path dir, Kind... kinds) {
		List<String> out = new ArrayList<>();
		if (dir == null || !Files.isDirectory(dir)) return out;
		try (Stream<Path> s = Files.list(dir)) {
			s.filter(Files::isRegularFile).forEach(p -> {
				Kind k = kindOf(p.getFileName().toString());
				for (Kind want : kinds) {
					if (k == want) {
						out.add(p.getFileName().toString());
						break;
					}
				}
			});
		} catch (IOException ignored) {
		}
		out.sort(Comparator.comparing(String::toLowerCase));
		return out;
	}

	// ---------------------------------------------------------------- ffmpeg

	public static synchronized Path ffmpeg() {
		if (!ffmpegChecked) {
			ffmpegCache = findFfmpeg();
			ffmpegChecked = true;
			LowUIClient.LOG.info("ffmpeg: {}", ffmpegCache == null ? "NOT FOUND" : ffmpegCache);
		}
		return ffmpegCache;
	}

	public static synchronized void rescanFfmpeg() {
		ffmpegChecked = false;
		ffmpegCache = null;
	}

	private static Path findFfmpeg() {
		List<Path> candidates = List.of(
				FFMPEG_DIR.resolve("ffmpeg.exe"), FFMPEG_DIR.resolve("ffmpeg"),
				ROOT.resolve("ffmpeg.exe"), ROOT.resolve("ffmpeg"));
		for (Path c : candidates) {
			if (Files.isRegularFile(c) && works(c)) return c;
		}
		// e.g. an unzipped "ffmpeg-7.x-essentials_build/bin/ffmpeg.exe" dropped into the folder
		try (Stream<Path> s = Files.walk(FFMPEG_DIR, 4)) {
			List<Path> found = s.filter(Files::isRegularFile).filter(p -> {
				String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
				return n.equals("ffmpeg.exe") || n.equals("ffmpeg");
			}).toList();
			for (Path c : found) {
				if (works(c)) return c;
			}
		} catch (IOException ignored) {
		}
		Path onPath = Path.of("ffmpeg");
		return works(onPath) ? onPath : null;
	}

	private static boolean works(Path exe) {
		try {
			exe.toFile().setExecutable(true);
			Process p = new ProcessBuilder(exe.toString(), "-version")
					.redirectErrorStream(true).start();
			p.getInputStream().readAllBytes();
			if (!p.waitFor(8, TimeUnit.SECONDS)) {
				p.destroyForcibly();
				return false;
			}
			return p.exitValue() == 0;
		} catch (Exception e) {
			return false;
		}
	}

	/** If you put ffmpeg(.exe) into src/main/resources/lowui/ffmpeg/ before building, it is unpacked here. */
	public static void extractBundledFfmpeg() {
		for (String name : new String[] {"ffmpeg.exe", "ffmpeg"}) {
			Path target = FFMPEG_DIR.resolve(name);
			if (Files.exists(target)) continue;
			try (InputStream in = LowPaths.class.getResourceAsStream("/lowui/ffmpeg/" + name)) {
				if (in == null) continue;
				Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
				target.toFile().setExecutable(true);
				LowUIClient.LOG.info("Extracted bundled {}", name);
			} catch (IOException e) {
				LowUIClient.LOG.warn("Could not extract bundled {}", name, e);
			}
		}
	}

	public static void open(Path dir) {
		try {
			Files.createDirectories(dir);
			String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
			ProcessBuilder pb;
			if (os.contains("win")) pb = new ProcessBuilder("explorer.exe", dir.toString());
			else if (os.contains("mac")) pb = new ProcessBuilder("open", dir.toString());
			else pb = new ProcessBuilder("xdg-open", dir.toString());
			pb.start();
		} catch (Exception e) {
			LowUIClient.LOG.warn("Could not open {}", dir, e);
		}
	}
}
