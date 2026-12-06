package dev.lowui;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.TitleScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LowUIClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("LowUI");

    @Override
    public void onInitializeClient() {
        LowConfig.load();

        // Swap the vanilla title screen for LowUI's.
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof TitleScreen) {
                client.gui.setScreen(new LowTitleScreen());
            }
        });

        // Stop decoding as soon as no LowUI screen is open (in a world, in other menus).
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (MediaPlayer.I.isActive() && !(client.gui.screen() instanceof LowScreen)) {
                MediaPlayer.I.stop();
            }
        });
    }
}
