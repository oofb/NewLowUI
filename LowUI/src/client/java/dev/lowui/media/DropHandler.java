package dev.lowui.media;

import dev.lowui.LowPaths;
import dev.lowui.LowUIClient;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWDropCallback;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Drag and drop. Hooks GLFW's drop callback (keeping the vanilla one chained for resource packs).
 * While the LowUI menu is on screen, GIF/MP4/PNG/... go to lowui/media and audio files to lowui/audio.
 */
public final class DropHandler {
	private DropHandler() {}

	private static boolean installed;
	private static GLFWDropCallback previous;

	public static void install() {
		if (installed) return;
		long window = GLFW.glfwGetCurrentContext();
		if (window == 0L) return;
		installed = true;
		previous = GLFW.glfwSetDropCallback(window, (w, count, names) -> {
			List<Path> files = new ArrayList<>();
			try {
				for (int i = 0; i < count; i++) files.add(Path.of(GLFWDropCallback.getName(names, i)));
			} catch (Throwable t) {
				LowUIClient.LOG.warn("Could not read dropped file names", t);
			}
			boolean consumed = LowMedia.menuVisible() && accept(files);
			if (!consumed && previous != null) previous.invoke(w, count, names);
		});
	}

	private static boolean accept(List<Path> files) {
		List<Path> usable = new ArrayList<>();
		for (Path p : files) {
			if (Files.isRegularFile(p) && LowPaths.kindOf(p.getFileName().toString()) != LowPaths.Kind.NONE) usable.add(p);
		}
		if (usable.isEmpty()) return false;

		Thread t = new Thread(() -> importFiles(usable), "LowUI-Import");
		t.setDaemon(true);
		t.start();
		return true;
	}

	private static void importFiles(List<Path> files) {
		String lastBg = null;
		String lastAudio = null;
		List<String> added = new ArrayList<>();
		for (Path src : files) {
			String name = src.getFileName().toString();
			LowPaths.Kind kind = LowPaths.kindOf(name);
			Path dir = kind == LowPaths.Kind.AUDIO ? LowPaths.AUDIO : LowPaths.MEDIA;
			try {
				Path dest = uniqueTarget(dir, src);
				if (!Files.exists(dest)) Files.copy(src, dest, StandardCopyOption.REPLACE_EXISTING);
				String finalName = dest.getFileName().toString();
				added.add(finalName);
				if (kind == LowPaths.Kind.AUDIO) lastAudio = finalName;
				else lastBg = finalName;
			} catch (Exception e) {
				LowUIClient.LOG.warn("Could not import {}", src, e);
			}
		}
		final String bg = lastBg;
		final String au = lastAudio;
		final String msg = added.isEmpty() ? "Import failed" : "Added: " + String.join(", ", added);
		Minecraft.getInstance().execute(() -> {
			LowMedia.invalidateLists();
			if (bg != null) LowMedia.selectBackground(bg);
			if (au != null) LowMedia.selectAudio(au);
			LowMedia.addNotice(msg);
		});
	}

	/** Same name + same size already there -> reuse (returns the existing path); otherwise a free name. */
	private static Path uniqueTarget(Path dir, Path src) throws Exception {
		String name = src.getFileName().toString();
		Path dest = dir.resolve(name);
		if (Files.exists(dest) && Files.size(dest) == Files.size(src)) return dest;
		int dot = name.lastIndexOf('.');
		String base = dot < 0 ? name : name.substring(0, dot);
		String ext = dot < 0 ? "" : name.substring(dot);
		int i = 1;
		while (Files.exists(dest)) dest = dir.resolve(base + "-" + (i++) + ext);
		return dest;
	}
}
