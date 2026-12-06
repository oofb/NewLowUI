package dev.lowui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** All LowUI settings. Saved to .minecraft/config/lowui/config.json */
public final class LowConfig {
    private static LowConfig INSTANCE = new LowConfig();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // media
    public String background = "";
    public String audio = "";
    public boolean useVideoAudio = true;
    public int volume = 60;          // 0..100
    public int fps = 60;             // 30 / 60 / 90 / 120
    public int resolution = 1080;    // internal decode height: 720 / 1080 / 1440 / 2160
    public String smoothing = "off"; // off / blend / mci (frame interpolation, heavy)

    // look
    public int glow = 70;            // 0..100
    public int dim = 25;             // 0..90 (% black over the background)
    public int animSpeed = 100;      // 25..200 (%)
    public int parallax = 40;        // 0..100
    public boolean edgeGlow = true;
    public boolean showVersion = true;
    public String align = "left";        // left / center
    public String buttonStyle = "minimal"; // minimal / filled / outline
    public String accentMode = "Auto";   // Auto or a preset name below

    public static final Map<String, Integer> ACCENTS = new LinkedHashMap<>();
    static {
        ACCENTS.put("Auto", 0);
        ACCENTS.put("White", 0xFFFFFF);
        ACCENTS.put("Cyan", 0x4FD8FF);
        ACCENTS.put("Pink", 0xFF6FB5);
        ACCENTS.put("Gold", 0xFFC94D);
        ACCENTS.put("Mint", 0x6BFFB8);
        ACCENTS.put("Red", 0xFF5555);
        ACCENTS.put("Violet", 0xA77BFF);
    }

    public static final Set<String> VIDEO_EXT = Set.of("mp4", "mkv", "webm", "mov", "avi", "m4v", "gif");
    public static final Set<String> IMAGE_EXT = Set.of("png", "jpg", "jpeg", "webp", "bmp");
    public static final Set<String> AUDIO_EXT = Set.of("mp3", "ogg", "wav", "flac", "m4a", "aac", "opus");

    public static LowConfig get() {
        return INSTANCE;
    }

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("lowui");
    }

    public static Path backgroundsDir() {
        return dir().resolve("backgrounds");
    }

    public static Path audioDir() {
        return dir().resolve("audio");
    }

    public static void load() {
        try {
            Files.createDirectories(backgroundsDir());
            Files.createDirectories(audioDir());
            Files.createDirectories(dir().resolve("ffmpeg"));
            Path f = dir().resolve("config.json");
            if (Files.exists(f)) {
                try (Reader r = Files.newBufferedReader(f)) {
                    LowConfig c = GSON.fromJson(r, LowConfig.class);
                    if (c != null) INSTANCE = c;
                }
            }
            save();
        } catch (Exception e) {
            LowUIClient.LOG.warn("Could not load LowUI config", e);
        }
    }

    public static void save() {
        try {
            Files.createDirectories(dir());
            try (Writer w = Files.newBufferedWriter(dir().resolve("config.json"))) {
                GSON.toJson(INSTANCE, w);
            }
        } catch (Exception e) {
            LowUIClient.LOG.warn("Could not save LowUI config", e);
        }
    }

    public static int accentOverride() {
        Integer v = ACCENTS.get(INSTANCE.accentMode);
        return v == null ? 0 : v;
    }

    public static List<String> listFiles(Path dir, Set<String> exts) {
        List<String> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(Files::isRegularFile).forEach(p -> {
                String n = p.getFileName().toString();
                int i = n.lastIndexOf('.');
                if (i > 0 && exts.contains(n.substring(i + 1).toLowerCase(Locale.ROOT))) out.add(n);
            });
        } catch (Exception ignored) {
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }
}
