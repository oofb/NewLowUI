package dev.lowui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

/**
 * Decodes the background (GIF / MP4 / PNG ...) and the audio through ffmpeg.
 * Video: ffmpeg -> raw RGBA frames over a pipe -> one DynamicTexture, paced at the configured FPS.
 * Audio: ffmpeg -> 48 kHz 16-bit stereo PCM -> javax.sound SourceDataLine (looping).
 */
public final class MediaPlayer {
    public static final MediaPlayer I = new MediaPlayer();

    private final Object lock = new Object();
    private volatile int gen = 0;
    private Process vProc, aProc;
    private String signature = "";
    private boolean hookAdded;

    private volatile boolean active;
    private int frameW, frameH;
    private ByteBuffer pending;
    private volatile boolean dirty;
    private volatile boolean hasFrame;

    private DynamicTexture tex;
    private final Identifier texId = Identifier.fromNamespaceAndPath("lowui", "background");
    private int texW, texH;

    private volatile int targetAccent = 0x66CCFF;
    private float cr = 0x66, cg = 0xCC, cb = 0xFF;

    /** Short human-readable state, shown on screen when something is wrong. */
    public volatile String status = "";

    private MediaPlayer() {
    }

    public boolean isActive() {
        return active;
    }

    // ------------------------------------------------------------------ start / stop

    public synchronized void start(Minecraft mc, boolean force) {
        LowConfig c = LowConfig.get();
        int ww = Math.max(2, mc.getWindow().getWidth());
        int wh = Math.max(2, mc.getWindow().getHeight());
        int H = c.resolution & ~1;
        int W = Math.round(H * (ww / (float) wh)) & ~1;

        Path bg = c.background.isEmpty() ? null : LowConfig.backgroundsDir().resolve(c.background);
        String audioName = c.audio;
        boolean bgIsVideo = bg != null && LowConfig.VIDEO_EXT.contains(LowConfig.ext(c.background))
                && !LowConfig.ext(c.background).equals("gif");
        Path audioSrc = null;
        if (!audioName.isEmpty() && Files.exists(LowConfig.audioDir().resolve(audioName))) {
            audioSrc = LowConfig.audioDir().resolve(audioName);
        } else if (c.useVideoAudio && bgIsVideo && Files.exists(bg)) {
            audioSrc = bg;
        }

        String sig = bg + "|" + W + "x" + H + "|" + c.fps + "|" + c.smoothing + "|" + audioSrc;
        if (!force && active && sig.equals(signature)) return;

        stop();
        signature = sig;
        active = true;

        if (bg == null || !Files.exists(bg)) {
            status = "No background yet. Drop a GIF, MP4 or PNG onto this screen.";
            return;
        }
        String ff = FFmpeg.path();
        if (ff == null) {
            status = "FFmpeg not found. Drop ffmpeg.exe onto this screen, or put it in config/lowui/ffmpeg/";
            return;
        }
        status = "";

        if (!hookAdded) {
            hookAdded = true;
            Runtime.getRuntime().addShutdownHook(new Thread(this::killProcesses, "LowUI-ffmpeg-cleanup"));
        }

        final int myGen = ++gen;
        frameW = W;
        frameH = H;
        pending = ByteBuffer.allocateDirect(W * H * 4);
        hasFrame = false;
        dirty = false;

        final boolean still = LowConfig.IMAGE_EXT.contains(LowConfig.ext(c.background));
        final int fps = c.fps;
        final String smoothing = c.smoothing;
        final ByteBuffer buf = pending;
        final Path bgF = bg;
        Thread vt = new Thread(() -> videoLoop(myGen, ff, bgF, W, H, still, fps, smoothing, buf), "LowUI-video");
        vt.setDaemon(true);
        vt.start();

        if (audioSrc != null) {
            final Path src = audioSrc;
            Thread at = new Thread(() -> audioLoop(myGen, ff, src), "LowUI-audio");
            at.setDaemon(true);
            at.start();
        }
    }

    public synchronized void stop() {
        gen++;
        active = false;
        killProcesses();
    }

    private void killProcesses() {
        Process v = vProc, a = aProc;
        vProc = null;
        aProc = null;
        if (v != null) v.destroyForcibly();
        if (a != null) a.destroyForcibly();
    }

    // ------------------------------------------------------------------ video thread

    private void videoLoop(int myGen, String ff, Path bg, int W, int H, boolean still, int fps,
                           String smoothing, ByteBuffer out) {
        List<String> cmd = new ArrayList<>(List.of(ff, "-hide_banner", "-loglevel", "error", "-nostdin",
                "-threads", "0"));
        if (!still) {
            cmd.addAll(List.of("-hwaccel", "auto"));
            cmd.addAll(List.of("-stream_loop", "-1"));
        }
        cmd.addAll(List.of("-i", bg.toString(), "-an", "-sn"));
        String rate = smoothing.equals("off") ? "fps=" + fps : "minterpolate=fps=" + fps + ":mi_mode=" + smoothing;
        String vf = (still ? "" : rate + ",")
                + "scale=" + W + ":" + H + ":force_original_aspect_ratio=increase:flags=bilinear,"
                + "crop=" + W + ":" + H + ",format=rgba";
        if (still) cmd.addAll(List.of("-frames:v", "1"));
        cmd.addAll(List.of("-vf", vf, "-f", "rawvideo", "-pix_fmt", "rgba", "-"));

        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectError(ProcessBuilder.Redirect.to(LowConfig.dir().resolve("ffmpeg.log").toFile()));
            Process p = pb.start();
            synchronized (this) {
                if (gen != myGen) {
                    p.destroyForcibly();
                    return;
                }
                vProc = p;
            }
            int len = W * H * 4;
            byte[] frame = new byte[len];
            long frameNanos = 1_000_000_000L / Math.max(1, fps);
            long next = System.nanoTime();
            int n = 0;
            long winStart = System.nanoTime();
            int winFrames = 0;
            try (InputStream in = p.getInputStream()) {
                while (gen == myGen) {
                    int got = in.readNBytes(frame, 0, len);
                    if (got < len) {
                        if (n == 0) status = "FFmpeg could not decode this file. See config/lowui/ffmpeg.log";
                        break;
                    }
                    synchronized (lock) {
                        if (gen != myGen) break;
                        out.put(0, frame, 0, len);
                        dirty = true;
                    }
                    if (n % 3 == 0) sampleAccent(frame, W, H);
                    n++;
                    if (still) break;

                    // measure how fast ffmpeg really delivers frames
                    winFrames++;
                    long now = System.nanoTime();
                    if (now - winStart >= 2_000_000_000L) {
                        float real = winFrames * 1_000_000_000f / (now - winStart);
                        if (real < fps * 0.88f) {
                            status = "Video decoding at " + Math.round(real) + " fps (target " + fps
                                    + "). Lower Quality or Frame rate in Settings.";
                        } else if (status.startsWith("Video decoding")) {
                            status = "";
                        }
                        winStart = now;
                        winFrames = 0;
                    }

                    // pace: sleep most of the wait, spin for the last bit (Windows sleeps are coarse)
                    next += frameNanos;
                    long wait = next - System.nanoTime();
                    if (wait > 2_000_000L) LockSupport.parkNanos(wait - 1_500_000L);
                    while (next - System.nanoTime() > 0) Thread.onSpinWait();
                    if (next - System.nanoTime() < -frameNanos * 4) next = System.nanoTime();
                }
            }
        } catch (Throwable t) {
            if (gen == myGen) status = "Video error: " + t.getMessage();
            LowUIClient.LOG.warn("LowUI video thread failed", t);
        }
    }

    // ------------------------------------------------------------------ audio thread

    private void audioLoop(int myGen, String ff, Path src) {
        SourceDataLine line = null;
        try {
            AudioFormat fmt = new AudioFormat(48000f, 16, 2, true, false);
            line = AudioSystem.getSourceDataLine(fmt);
            line.open(fmt, 48000 * 4 / 4); // ~250 ms buffer
            line.start();
            Process p = new ProcessBuilder(ff, "-hide_banner", "-loglevel", "error", "-nostdin",
                    "-stream_loop", "-1", "-i", src.toString(),
                    "-vn", "-sn", "-ac", "2", "-ar", "48000", "-f", "s16le", "-")
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            synchronized (this) {
                if (gen != myGen) {
                    p.destroyForcibly();
                    return;
                }
                aProc = p;
            }
            byte[] buf = new byte[8192];
            try (InputStream in = p.getInputStream()) {
                while (gen == myGen) {
                    int n = in.read(buf);
                    if (n <= 0) break;
                    n &= ~3;
                    float vol = LowConfig.get().volume / 100f;
                    applyGain(buf, n, vol * vol);
                    line.write(buf, 0, n);
                }
            }
        } catch (Throwable t) {
            LowUIClient.LOG.warn("LowUI audio failed (is java.desktop available?)", t);
        } finally {
            if (line != null) {
                try {
                    line.stop();
                    line.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void applyGain(byte[] b, int n, float gain) {
        if (gain >= 0.999f) return;
        for (int i = 0; i + 1 < n; i += 2) {
            int s = (short) ((b[i] & 0xFF) | (b[i + 1] << 8));
            s = Math.round(s * gain);
            b[i] = (byte) s;
            b[i + 1] = (byte) (s >> 8);
        }
    }

    // ------------------------------------------------------------------ accent colour

    private void sampleAccent(byte[] b, int W, int H) {
        int total = W * H;
        int step = Math.max(1, total / 6000);
        double rs = 0, gs = 0, bs = 0, ws = 0;
        for (int p = 0; p < total; p += step) {
            int i = p * 4;
            int r = b[i] & 255, g = b[i + 1] & 255, bl = b[i + 2] & 255;
            int mx = Math.max(r, Math.max(g, bl)), mn = Math.min(r, Math.min(g, bl));
            double sat = mx == 0 ? 0 : (mx - mn) / (double) mx;
            double w = 0.05 + sat * sat * (0.4 + mx / 255.0);
            rs += r * w;
            gs += g * w;
            bs += bl * w;
            ws += w;
        }
        if (ws <= 0) return;
        float r = (float) (rs / ws) / 255f, g = (float) (gs / ws) / 255f, bl = (float) (bs / ws) / 255f;
        // to HSV, push saturation/brightness so the glow always reads clearly
        float mx = Math.max(r, Math.max(g, bl)), mn = Math.min(r, Math.min(g, bl));
        float d = mx - mn, h;
        if (d == 0) h = 0;
        else if (mx == r) h = ((g - bl) / d) % 6f;
        else if (mx == g) h = (bl - r) / d + 2f;
        else h = (r - g) / d + 4f;
        if (h < 0) h += 6f;
        float s = mx == 0 ? 0 : d / mx;
        s = Ui.clamp(Math.max(s * 1.3f, 0.45f), 0f, 1f);
        float v = Math.max(mx, 0.92f);
        float c = v * s, x = c * (1 - Math.abs(h % 2f - 1)), m = v - c;
        float rr, gg, bb;
        int sector = (int) h;
        switch (sector) {
            case 0 -> { rr = c; gg = x; bb = 0; }
            case 1 -> { rr = x; gg = c; bb = 0; }
            case 2 -> { rr = 0; gg = c; bb = x; }
            case 3 -> { rr = 0; gg = x; bb = c; }
            case 4 -> { rr = x; gg = 0; bb = c; }
            default -> { rr = c; gg = 0; bb = x; }
        }
        targetAccent = (Math.round((rr + m) * 255) << 16) | (Math.round((gg + m) * 255) << 8) | Math.round((bb + m) * 255);
    }

    /** Smoothed accent (0xRRGGBB). Uses the preset from settings unless it is on Auto. */
    public int accent(float dt) {
        int over = LowConfig.accentOverride();
        int t = targetAccent;
        float k = 1f - (float) Math.exp(-dt * 6f);
        cr += (((t >> 16) & 255) - cr) * k;
        cg += (((t >> 8) & 255) - cg) * k;
        cb += ((t & 255) - cb) * k;
        int auto = (Math.round(cr) << 16) | (Math.round(cg) << 8) | Math.round(cb);
        return over != 0 ? over : auto;
    }

    // ------------------------------------------------------------------ texture + drawing (render thread)

    private void ensureTexture(Minecraft mc) {
        if (tex != null && texW == frameW && texH == frameH) return;
        if (tex != null) {
            mc.getTextureManager().release(texId);
            tex = null;
        }
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, frameW, frameH, false);
        tex = new DynamicTexture(() -> "lowui_background", img);
        mc.getTextureManager().register(texId, tex);
        texW = frameW;
        texH = frameH;
    }

    private void upload(Minecraft mc) {
        if (!dirty || frameW == 0) return;
        ensureTexture(mc);
        synchronized (lock) {
            if (!dirty || pending == null) return;
            NativeImage px = tex.getPixels();
            if (px == null) return;
            MemoryUtil.memCopy(MemoryUtil.memAddress(pending), px.getPointer(), (long) frameW * frameH * 4L);
            dirty = false;
        }
        tex.upload();
        hasFrame = true;
    }

    /** Draws the background, slightly oversized so the parallax shift never shows an edge. */
    public void draw(GuiGraphicsExtractor g, Minecraft mc, int sw, int sh, float offX, float offY, int margin, int accent) {
        upload(mc);
        if (hasFrame && tex != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, texId,
                    Math.round(-margin + offX), Math.round(-margin + offY),
                    0f, 0f, sw + margin * 2, sh + margin * 2,
                    texW, texH, texW, texH);
        } else {
            int top = Ui.lerpRgb(0x050508, accent, 0.22f);
            g.fillGradient(0, 0, sw, sh, Ui.argb(1f, top), 0xFF050508);
        }
    }
}
