package dev.lowui;

import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

/** Handles files dragged onto a LowUI screen. */
public final class Importer {
    private Importer() {
    }

    public static volatile String lastMessage = "";
    public static volatile long lastMessageAt = 0;

    public static void importFiles(List<Path> paths) {
        String bg = null, au = null, ff = null;
        for (Path p : paths) {
            try {
                if (!Files.isRegularFile(p)) continue;
                String name = p.getFileName().toString();
                String lower = name.toLowerCase(Locale.ROOT);
                String ext = LowConfig.ext(name);

                if (lower.equals("ffmpeg.exe") || lower.equals("ffmpeg")) {
                    Files.createDirectories(FFmpeg.folder());
                    Path t = FFmpeg.folder().resolve(FFmpeg.exeName());
                    Files.copy(p, t, StandardCopyOption.REPLACE_EXISTING);
                    t.toFile().setExecutable(true);
                    FFmpeg.reset();
                    ff = name;
                } else if (LowConfig.VIDEO_EXT.contains(ext) || LowConfig.IMAGE_EXT.contains(ext)) {
                    Files.createDirectories(LowConfig.backgroundsDir());
                    Files.copy(p, LowConfig.backgroundsDir().resolve(name), StandardCopyOption.REPLACE_EXISTING);
                    LowConfig.get().background = name;
                    bg = name;
                } else if (LowConfig.AUDIO_EXT.contains(ext)) {
                    Files.createDirectories(LowConfig.audioDir());
                    Files.copy(p, LowConfig.audioDir().resolve(name), StandardCopyOption.REPLACE_EXISTING);
                    LowConfig.get().audio = name;
                    au = name;
                }
            } catch (Exception e) {
                LowUIClient.LOG.warn("Import failed for {}", p, e);
                set("Could not import " + p.getFileName() + ": " + e.getMessage());
                return;
            }
        }
        if (bg == null && au == null && ff == null) {
            set("Unsupported file. Use GIF, MP4, MKV, WEBM, MOV, PNG, JPG, MP3, OGG, WAV, FLAC.");
            return;
        }
        LowConfig.save();
        StringBuilder sb = new StringBuilder();
        if (ff != null) sb.append("FFmpeg installed  ");
        if (bg != null) sb.append("Background: ").append(bg).append("  ");
        if (au != null) sb.append("Audio: ").append(au);
        set(sb.toString().trim());
        MediaPlayer.I.start(Minecraft.getInstance(), true);
    }

    private static void set(String m) {
        lastMessage = m;
        lastMessageAt = System.currentTimeMillis();
    }
}
