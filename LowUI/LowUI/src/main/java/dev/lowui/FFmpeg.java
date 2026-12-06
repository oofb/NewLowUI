package dev.lowui;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

/**
 * Finds ffmpeg. Search order:
 *  1. .minecraft/config/lowui/ffmpeg/ffmpeg(.exe)   (drop it here, or drag it onto the LowUI screen)
 *  2. .minecraft/config/lowui/ffmpeg(.exe)
 *  3. .minecraft/ffmpeg(.exe)
 *  4. bundled inside the jar: src/main/resources/lowui/bin/ffmpeg(.exe)  (extracted on first run)
 *  5. ffmpeg on your system PATH
 */
public final class FFmpeg {
    private static String cached;
    private static boolean searched;

    private FFmpeg() {
    }

    public static String exeName() {
        return System.getProperty("os.name", "").toLowerCase().contains("win") ? "ffmpeg.exe" : "ffmpeg";
    }

    public static Path folder() {
        return LowConfig.dir().resolve("ffmpeg");
    }

    public static synchronized void reset() {
        searched = false;
        cached = null;
    }

    /** @return the path/command to run ffmpeg, or null if not found */
    public static synchronized String path() {
        if (searched) return cached;
        searched = true;
        String exe = exeName();
        Path[] candidates = {
                folder().resolve(exe),
                LowConfig.dir().resolve(exe),
                FabricLoader.getInstance().getGameDir().resolve(exe)
        };
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                p.toFile().setExecutable(true);
                cached = p.toAbsolutePath().toString();
                return cached;
            }
        }
        // bundled inside the jar
        try (InputStream in = FFmpeg.class.getResourceAsStream("/lowui/bin/" + exe)) {
            if (in != null) {
                Files.createDirectories(folder());
                Path target = folder().resolve(exe);
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                target.toFile().setExecutable(true);
                cached = target.toAbsolutePath().toString();
                return cached;
            }
        } catch (Exception e) {
            LowUIClient.LOG.warn("Could not extract bundled ffmpeg", e);
        }
        // PATH
        try {
            Process p = new ProcessBuilder("ffmpeg", "-version")
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (p.waitFor(4, TimeUnit.SECONDS) && p.exitValue() == 0) {
                cached = "ffmpeg";
                return cached;
            }
            p.destroyForcibly();
        } catch (Exception ignored) {
        }
        return null;
    }
}
