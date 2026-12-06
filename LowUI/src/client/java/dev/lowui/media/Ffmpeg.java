package dev.lowui.media;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tiny ffmpeg helper: probes a file by parsing the stderr banner (no ffprobe needed). */
final class Ffmpeg {
	private Ffmpeg() {}

	record Info(int w, int h, float fps, boolean hasAudio) {}

	private static final Pattern VIDEO_LINE = Pattern.compile("(?m)^.*Video:.*$");
	private static final Pattern SIZE = Pattern.compile("\\b(\\d{2,5})x(\\d{2,5})\\b");
	private static final Pattern FPS = Pattern.compile("(\\d+(?:\\.\\d+)?) fps");

	static Info probe(Path ffmpeg, Path file) {
		try {
			Process p = new ProcessBuilder(ffmpeg.toString(), "-hide_banner", "-i", file.toString())
					.redirectErrorStream(true).start();
			String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			p.waitFor(15, TimeUnit.SECONDS);
			p.destroyForcibly();

			boolean audio = out.contains("Audio:");
			Matcher v = VIDEO_LINE.matcher(out);
			if (!v.find()) return new Info(0, 0, 0f, audio);
			String line = v.group();
			line = line.substring(line.indexOf("Video:"));

			int w = 0, h = 0;
			Matcher sz = SIZE.matcher(line);
			if (sz.find()) {
				w = Integer.parseInt(sz.group(1));
				h = Integer.parseInt(sz.group(2));
			}
			float fps = 0f;
			Matcher f = FPS.matcher(line);
			if (f.find()) fps = Float.parseFloat(f.group(1));
			return new Info(w, h, fps, audio);
		} catch (Exception e) {
			return null;
		}
	}
}
