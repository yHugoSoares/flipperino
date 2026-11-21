package com.flipperino;

import com.flipperino.alert.AlertManager;
import com.flipperino.config.ConfigManager;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.OpportunityFeedClient;
import com.flipperino.feed.OpportunityStore;
import com.flipperino.journal.JournalManager;
import com.flipperino.rest.RestClient;
import com.flipperino.ui.ConfigScreen;
import com.flipperino.ui.ConnectionHud;
import com.flipperino.ui.FlipListScreen;
import com.flipperino.ui.MinecraftAlertSink;
import com.flipperino.ui.JournalScreen;
import com.flipperino.ui.WatchlistManager;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.concurrent.Executor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint.
 *
 * <p>This mod is display-only by design. It reads data produced by the Flipperino backend and
 * renders it; it never simulates input, sends purchase packets, or interacts with GUIs on the
 * player's behalf.
 */
public final class FlipperinoClient implements ClientModInitializer {
    public static final String MOD_ID = "flipperino";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        String version = FabricLoader.getInstance()
                .getModContainer(MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("dev");

        ConfigManager configs = ConfigManager.defaultConfig();
        Executor clientThread = task -> Minecraft.getInstance().execute(task);
        MinecraftAlertSink sink = new MinecraftAlertSink();
        AlertManager alerts = new AlertManager(configs::get, sink);
        OpportunityStore store = new OpportunityStore();

        OpportunityFeedClient feed = new OpportunityFeedClient(
                configs::get,
                clientThread,
                alerts::onStatus,
                opportunities -> {
                    store.replace(opportunities);
                    alerts.onSnapshot(opportunities);
                },
                opportunity -> {
                    store.upsert(opportunity);
                    alerts.onOpportunity(opportunity);
                },
                LOGGER);
        feed.start();

        WatchlistManager watchlist = new WatchlistManager(
                FabricLoader.getInstance().getConfigDir().resolve("flipperino-watchlist.json"));
        JournalManager journal = new JournalManager(
                FabricLoader.getInstance().getConfigDir().resolve("flipperino-journal.json"));
        RestClient restClient = new RestClient(configs::get, clientThread, LOGGER);

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(MOD_ID, "feed_status"),
                new ConnectionHud(feed::status, configs::get));

        KeyMapping flipsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.flipperino.open_flips",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F8,
                KeyMapping.Category.MISC));
        KeyMapping configKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.flipperino.open_config",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F9,
                KeyMapping.Category.MISC));
        KeyMapping journalKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.flipperino.open_journal",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F10,
                KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (flipsKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.setScreenAndShow(new FlipListScreen(
                            null,
                            store,
                            configs,
                            watchlist,
                            journal,
                            restClient,
                            feed::status,
                            feed));
                }
            }
            while (configKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.setScreenAndShow(new ConfigScreen(null, configs, feed));
                }
            }
            while (journalKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.setScreenAndShow(new JournalScreen(null, journal));
                }
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> feed.stop());

        FlipperinoConfig config = configs.get();
        LOGGER.info(
                "Flipperino {} initialized (display-only, no automation); config {}",
                version,
                configs.path());
        LOGGER.info("feed URL: {}", config.serverUrl);
    }
}
