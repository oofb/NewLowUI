package dev.lowui;

import dev.lowui.media.LowMedia;
import dev.lowui.screen.LowTitleScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.TitleScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LowUIClient implements ClientModInitializer {
	public static final String ID = "lowui";
	public static final Logger LOG = LoggerFactory.getLogger("LowUI");

	@Override
	public void onInitializeClient() {
		LowPaths.init();
		LowConfig.load();
		LowPaths.extractBundledFfmpeg();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			// Inside a world: free the decoder + audio.
			if (client.level != null) {
				LowMedia.stop();
				return;
			}
			// Swap the vanilla title screen for ours.
			if (LowConfig.get().enabled && client.screen instanceof TitleScreen) {
				client.setScreen(new LowTitleScreen());
			}
		});
		LOG.info("LowUI loaded. Data folder: {}", LowPaths.ROOT);
	}
}
