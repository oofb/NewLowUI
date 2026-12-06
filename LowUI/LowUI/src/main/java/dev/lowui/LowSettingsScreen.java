package dev.lowui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Everything is customizable here. Left click = next / drag sliders, right click = previous. */
public class LowSettingsScreen extends Screen implements LowScreen {
    private final Screen parent;
    private final Backdrop backdrop = new Backdrop();
    private final List<Row> rows = new ArrayList<>();
    private AnimButton done;
    private Row dragging;
    private float scroll, maxScroll;
    private int top, bottom;
    private final long openedAt = System.nanoTime();

    public LowSettingsScreen(Screen parent) {
        super(Component.literal("LowUI Settings"));
        this.parent = parent;
    }

    // ------------------------------------------------------------------ rows

    private abstract static class Row {
        String label;
        int x, y, w, h;
        float hover;

        abstract String value();

        void click(boolean right) {
        }

        boolean slider() {
            return false;
        }

        void drag(double mx) {
        }

        float frac() {
            return 0f;
        }
    }

    private static final class Cycle extends Row {
        final Supplier<List<String>> options;
        final Supplier<String> get;
        final Consumer<String> set;

        Cycle(String label, Supplier<List<String>> options, Supplier<String> get, Consumer<String> set) {
            this.label = label;
            this.options = options;
            this.get = get;
            this.set = set;
        }

        String value() {
            String v = get.get();
            return v.isEmpty() ? "None" : v;
        }

        void click(boolean right) {
            List<String> o = options.get();
            if (o.isEmpty()) return;
            int i = o.indexOf(get.get());
            i = right ? (i <= 0 ? o.size() - 1 : i - 1) : (i + 1) % o.size();
            set.accept(o.get(i));
        }
    }

    private static final class Slider extends Row {
        final int min, max;
        final IntSupplier get;
        final IntConsumer set;

        Slider(String label, int min, int max, IntSupplier get, IntConsumer set) {
            this.label = label;
            this.min = min;
            this.max = max;
            this.get = get;
            this.set = set;
        }

        String value() {
            return get.getAsInt() + "%";
        }

        boolean slider() {
            return true;
        }

        float frac() {
            return (get.getAsInt() - min) / (float) (max - min);
        }

        void drag(double mx) {
            float f = Ui.clamp((float) ((mx - x) / w), 0f, 1f);
            set.accept(Math.round(min + f * (max - min)));
        }
    }

    private static final class Toggle extends Row {
        final java.util.function.BooleanSupplier get;
        final java.util.function.Consumer<Boolean> set;

        Toggle(String label, java.util.function.BooleanSupplier get, java.util.function.Consumer<Boolean> set) {
            this.label = label;
            this.get = get;
            this.set = set;
        }

        String value() {
            return get.getAsBoolean() ? "On" : "Off";
        }

        void click(boolean right) {
            set.accept(!get.getAsBoolean());
        }
    }

    private static final class Action extends Row {
        final Runnable run;

        Action(String label, Runnable run) {
            this.label = label;
            this.run = run;
        }

        String value() {
            return "";
        }

        void click(boolean right) {
            run.run();
        }
    }

    private static List<String> withNone(List<String> files) {
        List<String> l = new ArrayList<>();
        l.add("");
        l.addAll(files);
        return l;
    }

    private void apply() {
        LowConfig.save();
        MediaPlayer.I.start(this.minecraft, false);
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        MediaPlayer.I.start(this.minecraft, false);
        rows.clear();
        LowConfig c = LowConfig.get();

        rows.add(new Cycle("Background",
                () -> withNone(LowConfig.listFiles(LowConfig.backgroundsDir(), merge())),
                () -> c.background, v -> { c.background = v; apply(); }));
        rows.add(new Cycle("Music file",
                () -> withNone(LowConfig.listFiles(LowConfig.audioDir(), LowConfig.AUDIO_EXT)),
                () -> c.audio, v -> { c.audio = v; apply(); }));
        rows.add(new Toggle("Use video's audio", () -> c.useVideoAudio, v -> { c.useVideoAudio = v; apply(); }));
        rows.add(new Slider("Volume", 0, 100, () -> c.volume, v -> { c.volume = v; LowConfig.save(); }));
        rows.add(new Cycle("Frame rate", () -> List.of("30", "60", "90", "120"),
                () -> String.valueOf(c.fps), v -> { c.fps = Integer.parseInt(v); apply(); }));
        rows.add(new Cycle("Quality (height)", () -> List.of("720", "1080", "1440", "2160"),
                () -> String.valueOf(c.resolution), v -> { c.resolution = Integer.parseInt(v); apply(); }));
        rows.add(new Cycle("Smoothing", () -> List.of("off", "blend", "mci"),
                () -> c.smoothing, v -> { c.smoothing = v; apply(); }));
        rows.add(new Cycle("Glow colour", () -> new ArrayList<>(LowConfig.ACCENTS.keySet()),
                () -> c.accentMode, v -> { c.accentMode = v; LowConfig.save(); }));
        rows.add(new Slider("Text glow", 0, 100, () -> c.glow, v -> { c.glow = v; LowConfig.save(); }));
        rows.add(new Slider("Dim", 0, 90, () -> c.dim, v -> { c.dim = v; LowConfig.save(); }));
        rows.add(new Slider("Animation speed", 25, 200, () -> c.animSpeed, v -> { c.animSpeed = v; LowConfig.save(); }));
        rows.add(new Slider("Parallax", 0, 100, () -> c.parallax, v -> { c.parallax = v; LowConfig.save(); }));
        rows.add(new Toggle("Edge glow", () -> c.edgeGlow, v -> { c.edgeGlow = v; LowConfig.save(); }));
        rows.add(new Cycle("Button style", () -> List.of("minimal", "filled", "outline"),
                () -> c.buttonStyle, v -> { c.buttonStyle = v; LowConfig.save(); }));
        rows.add(new Cycle("Alignment", () -> List.of("left", "center"),
                () -> c.align, v -> { c.align = v; LowConfig.save(); }));
        rows.add(new Toggle("Version text", () -> c.showVersion, v -> { c.showVersion = v; LowConfig.save(); }));
        rows.add(new Action("Open media folder", () -> {
            try {
                Util.getPlatform().openPath(LowConfig.dir());
            } catch (Throwable t) {
                LowUIClient.LOG.warn("Could not open folder", t);
            }
        }));
        rows.add(new Action("Reload media", () -> MediaPlayer.I.start(this.minecraft, true)));

        int colW = Math.min(180, (this.width - 48) / 2);
        int gap = 6, rowH = 20, vGap = 4;
        int startX = (this.width - (colW * 2 + gap)) / 2;
        top = 46;
        bottom = this.height - 36;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            r.x = startX + (i % 2) * (colW + gap);
            r.y = top + (i / 2) * (rowH + vGap);
            r.w = colW;
            r.h = rowH;
        }
        int contentH = ((rows.size() + 1) / 2) * (rowH + vGap);
        maxScroll = Math.max(0, contentH - (bottom - top));
        scroll = Math.min(scroll, maxScroll);

        done = new AnimButton("Done", (this.width - 100) / 2, this.height - 28, 100, 20, this::onClose);
    }

    private static java.util.Set<String> merge() {
        java.util.Set<String> s = new java.util.HashSet<>(LowConfig.VIDEO_EXT);
        s.addAll(LowConfig.IMAGE_EXT);
        return s;
    }

    // ------------------------------------------------------------------ render

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        LowConfig c = LowConfig.get();
        backdrop.frame(g, this.minecraft, this.width, this.height, mx, my, 0.22f);
        float dt = backdrop.dt;
        int accent = backdrop.accent;
        float glow = c.glow / 100f;
        float speed = c.animSpeed / 100f;
        float elapsed = (System.nanoTime() - openedAt) / 1_000_000_000f * speed;
        float intro = Ui.easeOut(elapsed / 0.4f);

        Ui.glowTextCentered(g, this.font, "LowUI Settings", this.width / 2, 10, 0xFFFFFF, accent, glow, intro);

        String ff = FFmpeg.path();
        String line = ff != null ? "FFmpeg ready" : "FFmpeg not found - drop ffmpeg.exe onto this screen";
        Ui.glowTextCentered(g, this.font, line, this.width / 2, 26, ff != null ? 0xBFE8C8 : 0xFF9090,
                ff != null ? accent : 0xFF5555, glow * 0.5f, 0.85f * intro);

        g.enableScissor(0, top, this.width, bottom);
        for (Row r : rows) {
            int ry = r.y - Math.round(scroll);
            boolean inside = my >= top && my < bottom && mx >= r.x && mx < r.x + r.w && my >= ry && my < ry + r.h;
            float target = (inside || r == dragging) ? 1f : 0f;
            r.hover += (target - r.hover) * (1f - (float) Math.exp(-dt * 14f * speed));
            float hv = Ui.smooth(r.hover);

            g.fill(r.x, ry, r.x + r.w, ry + r.h, Ui.argb(0.34f * intro, 0x000000));
            if (r.slider()) {
                int fw = Math.round(r.w * r.frac());
                g.fill(r.x, ry, r.x + fw, ry + r.h, Ui.argb(0.20f * intro, accent));
                g.fill(r.x, ry + r.h - 2, r.x + fw, ry + r.h, Ui.argb(intro, accent));
            }
            Ui.outline(g, r.x, ry, r.w, r.h, Ui.argb(intro * (0.10f + 0.65f * hv), accent));

            int ty = ry + (r.h - 8) / 2;
            int rgb = Ui.lerpRgb(0xB8B8B8, 0xFFFFFF, hv);
            Ui.glowText(g, this.font, r.label, r.x + 6, ty, rgb, accent, glow * (0.3f + 0.5f * hv), intro);
            String v = r.value();
            if (!v.isEmpty()) {
                int vw = this.font.width(v);
                Ui.glowText(g, this.font, v, r.x + r.w - vw - 6, ty, Ui.lerpRgb(0xFFFFFF, accent, 0.35f),
                        accent, glow * 0.7f, intro);
            }
        }
        g.disableScissor();

        done.update(dt, mx, my, speed);
        done.render(g, this.font, c, accent, intro, 0f);

        String hint = "Left click: next / drag   Right click: previous   Scroll: more   Drop files to import";
        Ui.glowTextCentered(g, this.font, hint, this.width / 2, this.height - 10, 0xC0C0C0, accent, glow * 0.3f, 0.7f * intro);
    }

    // ------------------------------------------------------------------ input

    private Row rowAt(double mx, double my) {
        if (my < top || my >= bottom) return null;
        for (Row r : rows) {
            int ry = r.y - Math.round(scroll);
            if (mx >= r.x && mx < r.x + r.w && my >= ry && my < ry + r.h) return r;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (done.contains(event.x(), event.y())) {
            done.action.run();
            return true;
        }
        Row r = rowAt(event.x(), event.y());
        if (r != null) {
            if (r.slider()) {
                dragging = r;
                r.drag(event.x());
            } else {
                r.click(event.button() == InputConstants.MOUSE_BUTTON_RIGHT);
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging != null) {
            dragging.drag(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != null) {
            dragging = null;
            LowConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Ui.clamp(scroll - (float) sy * 18f, 0f, maxScroll);
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        Importer.importFiles(paths);
        this.rebuildWidgets();
    }

    @Override
    public void onClose() {
        LowConfig.save();
        this.minecraft.gui.setScreen(parent);
    }
}
