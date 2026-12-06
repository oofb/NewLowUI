package dev.lowui;

import com.mojang.realmsclient.RealmsMainScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The LowUI main menu. */
public class LowTitleScreen extends Screen implements LowScreen {
    private final Backdrop backdrop = new Backdrop();
    private final List<AnimButton> buttons = new ArrayList<>();
    private AnimButton settingsButton;
    private long openedAt = System.nanoTime();
    private int logoX, logoY;

    public LowTitleScreen() {
        super(Component.literal("LowUI"));
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    protected void init() {
        MediaPlayer.I.start(this.minecraft, false);
        buttons.clear();
        LowConfig c = LowConfig.get();

        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add("Play");
        actions.add(() -> this.minecraft.gui.setScreen(new SelectWorldScreen(this)));
        labels.add("Multiplayer");
        actions.add(() -> this.minecraft.gui.setScreen(new JoinMultiplayerScreen(this)));
        labels.add("Realms");
        actions.add(() -> this.minecraft.gui.setScreen(new RealmsMainScreen(this)));
        if (FabricLoader.getInstance().isModLoaded("modmenu")) {
            labels.add("Mods");
            actions.add(this::openModMenu);
        }
        labels.add("Options");
        actions.add(() -> this.minecraft.gui.setScreen(new OptionsScreen(this, this.minecraft.options)));
        labels.add("Quit");
        actions.add(() -> this.minecraft.stop());

        int bw = 124, bh = 20, gap = 4;
        int total = labels.size() * bh + (labels.size() - 1) * gap;
        boolean center = c.align.equals("center");
        int x = center ? (this.width - bw) / 2 : Math.max(18, this.width / 16);
        int y0 = (this.height - total) / 2 + 14;
        for (int i = 0; i < labels.size(); i++) {
            buttons.add(new AnimButton(labels.get(i), x, y0 + i * (bh + gap), bw, bh, actions.get(i)));
        }
        logoX = center ? this.width / 2 : x + 8;
        logoY = y0 - 38;

        settingsButton = new AnimButton("Settings", this.width - 76, 8, 68, 16,
                () -> this.minecraft.gui.setScreen(new LowSettingsScreen(this)));
    }

    private void openModMenu() {
        try {
            Class<?> k = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
            Screen s = (Screen) k.getConstructor(Screen.class).newInstance(this);
            this.minecraft.gui.setScreen(s);
        } catch (Throwable t) {
            LowUIClient.LOG.warn("Could not open Mod Menu", t);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        LowConfig c = LowConfig.get();
        backdrop.frame(g, this.minecraft, this.width, this.height, mx, my, 0f);
        float dt = backdrop.dt;
        int accent = backdrop.accent;
        float speed = c.animSpeed / 100f;
        float glow = c.glow / 100f;
        float elapsed = (System.nanoTime() - openedAt) / 1_000_000_000f * speed;
        boolean center = c.align.equals("center");

        // logo: tinted with the background colour and a big halo in the same colour
        float logoIn = Ui.easeOut((elapsed - 0.05f) / 0.6f);
        g.pose().pushMatrix();
        float scale = 2.5f;
        String logo = "LowUI";
        float lw = this.font.width(logo) * scale;
        float lx = center ? logoX - lw / 2f : logoX;
        g.pose().translate(lx, logoY + (1f - logoIn) * -8f);
        g.pose().scale(scale, scale);
        int logoRgb = Ui.lerpRgb(0xFFFFFF, accent, 0.30f);
        Ui.glowText(g, this.font, logo, 0, 0, logoRgb, accent, Math.min(1f, glow * 1.3f), logoIn);
        Ui.glowText(g, this.font, logo, 0, 0, logoRgb, accent, Math.min(1f, glow * 1.3f), logoIn * 0.6f);
        g.pose().popMatrix();

        // buttons
        for (int i = 0; i < buttons.size(); i++) {
            AnimButton b = buttons.get(i);
            b.update(dt, mx, my, speed);
            float t = Ui.easeOut((elapsed - 0.18f - i * 0.06f) / 0.5f);
            b.render(g, this.font, c, accent, t, (1f - t) * (center ? 0f : -26f));
        }
        float st = Ui.easeOut((elapsed - 0.4f) / 0.5f);
        settingsButton.update(dt, mx, my, speed);
        settingsButton.render(g, this.font, c, accent, st, 0f);

        int tint = Ui.lerpRgb(0xE0E0E0, accent, 0.45f);

        // bottom-left version
        if (c.showVersion) {
            String mc = FabricLoader.getInstance().getModContainer("minecraft")
                    .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
            String v = "Minecraft " + mc + "  |  LowUI";
            Ui.glowText(g, this.font, v, 8, this.height - 14, tint, accent, glow * 0.5f, 0.85f);
        }

        // messages: status / last import / hint
        String msg = MediaPlayer.I.status;
        long since = System.currentTimeMillis() - Importer.lastMessageAt;
        if (since < 5000 && !Importer.lastMessage.isEmpty()) {
            float a = since > 4000 ? 1f - (since - 4000) / 1000f : 1f;
            Ui.glowTextCentered(g, this.font, Importer.lastMessage, this.width / 2, this.height - 28, tint, accent, glow, a);
        } else if (!msg.isEmpty()) {
            Ui.glowTextCentered(g, this.font, msg, this.width / 2, this.height - 28, tint, accent, glow, 0.9f);
        } else if (elapsed < 7f) {
            float a = Math.min(1f, (elapsed - 1.5f)) * Math.min(1f, (7f - elapsed));
            Ui.glowTextCentered(g, this.font, "Drop a GIF, MP4 or PNG here to change your background  -  add audio files for music",
                    this.width / 2, this.height - 28, tint, accent, glow * 0.6f, Math.max(0f, a) * 0.85f);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (AnimButton b : buttons) {
            if (b.contains(event.x(), event.y())) {
                b.action.run();
                return true;
            }
        }
        if (settingsButton != null && settingsButton.contains(event.x(), event.y())) {
            settingsButton.action.run();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        Importer.importFiles(paths);
    }
}
