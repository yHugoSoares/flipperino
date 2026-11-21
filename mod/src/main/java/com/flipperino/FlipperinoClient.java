package com.flipperino;

import com.flipperino.alert.AlertManager;
import com.flipperino.config.ConfigManager;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.OpportunityStore;
import com.flipperino.journal.JournalManager;
import com.flipperino.market.FeedControl;
import com.flipperino.market.LocalMarketFeed;
import com.flipperino.ui.ConfigScreen;
import com.flipperino.ui.ConnectionHud;
import com.flipperino.ui.FlipListScreen;
import com.flipperino.ui.JournalScreen;
import com.flipperino.ui.MinecraftAlertSink;
import com.flipperino.ui.WatchlistManager;
import java.util.concurrent.Executor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import com.mojang.brigadier.arguments.StringArgumentType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint.
 *
 * <p>Standalone by default: the mod reads the public Hypixel auction API directly, parses NBT,
 * and values the active BIN market locally. No Docker, FastAPI, or PostgreSQL is required.
 *
 * <p>Display-only by design: it never simulates input, sends purchase packets, or interacts with
 * GUIs on the player's behalf.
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

        LocalMarketFeed feed = new LocalMarketFeed(
                configs::get,
                clientThread,
                alerts::onStatus,
                opportunities -> {
                    store.replace(opportunities);
                    alerts.onSnapshot(opportunities);
                },
                LOGGER);
        feed.start();

        WatchlistManager watchlist = new WatchlistManager(
                FabricLoader.getInstance().getConfigDir().resolve("flipperino-watchlist.json"));
        JournalManager journal = new JournalManager(
                FabricLoader.getInstance().getConfigDir().resolve("flipperino-journal.json"));

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(MOD_ID, "feed_status"),
                new ConnectionHud(feed::status, configs::get));

        registerCommands(configs, store, watchlist, journal, feed);

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> feed.stop());

        FlipperinoConfig config = configs.get();
        LOGGER.info(
                "Flipperino {} initialized (standalone, display-only); config {}",
                version,
                configs.path());
        LOGGER.info(
                "local scanner: full scan {}s, fast poll {}s",
                config.scanIntervalSeconds,
                config.fastPollSeconds);
    }

    private void registerCommands(
            ConfigManager configs,
            OpportunityStore store,
            WatchlistManager watchlist,
            JournalManager journal,
            LocalMarketFeed feed) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) ->
                dispatcher.register(ClientCommands.literal("flipperino")
                        .executes(context -> {
                            openList(context.getSource(), configs, store, watchlist, journal, feed);
                            return 1;
                        })
                        .then(ClientCommands.literal("list").executes(context -> {
                            openList(context.getSource(), configs, store, watchlist, journal, feed);
                            return 1;
                        }))
                        .then(ClientCommands.literal("settings").executes(context -> {
                            context.getSource().getClient().setScreenAndShow(
                                    new ConfigScreen(null, configs, feed));
                            return 1;
                        }))
                        .then(ClientCommands.literal("journal").executes(context -> {
                            context.getSource().getClient().setScreenAndShow(
                                    new JournalScreen(null, journal));
                            return 1;
                        }))
                        .then(ClientCommands.literal("status").executes(context -> {
                            status(context.getSource(), feed, store);
                            return 1;
                        }))
                        .then(ClientCommands.literal("scan").executes(context -> {
                            feed.refreshNow();
                            context.getSource().sendFeedback(Component.literal(
                                    "[Flipperino] full scan requested"));
                            return 1;
                        }))
                        .then(ClientCommands.literal("dnd").executes(context -> {
                            FlipperinoConfig config = configs.get();
                            config.doNotDisturb = !config.doNotDisturb;
                            configs.save();
                            context.getSource().sendFeedback(Component.literal(
                                    "[Flipperino] do not disturb "
                                            + (config.doNotDisturb ? "ON" : "OFF")));
                            return 1;
                        }))
                        .then(ClientCommands.literal("watch")
                                .then(ClientCommands.argument("auction", StringArgumentType.word())
                                        .executes(context -> {
                                            String id = StringArgumentType.getString(context, "auction");
                                            if (!watchlist.contains(id)) {
                                                watchlist.toggle(id);
                                            }
                                            context.getSource().sendFeedback(Component.literal(
                                                    "[Flipperino] watching " + id));
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("unwatch")
                                .then(ClientCommands.argument("auction", StringArgumentType.word())
                                        .executes(context -> {
                                            String id = StringArgumentType.getString(context, "auction");
                                            if (watchlist.contains(id)) {
                                                watchlist.toggle(id);
                                            }
                                            context.getSource().sendFeedback(Component.literal(
                                                    "[Flipperino] no longer watching " + id));
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("help").executes(context -> {
                            help(context.getSource());
                            return 1;
                        }))));
    }

    private static void openList(
            FabricClientCommandSource source,
            ConfigManager configs,
            OpportunityStore store,
            WatchlistManager watchlist,
            JournalManager journal,
            LocalMarketFeed feed) {
        source.getClient().setScreenAndShow(new FlipListScreen(
                null,
                store,
                configs,
                watchlist,
                journal,
                feed,
                feed::status,
                feed));
    }

    private static void status(
            FabricClientCommandSource source,
            LocalMarketFeed feed,
            OpportunityStore store) {
        source.sendFeedback(Component.literal(
                "[Flipperino] " + feed.status().label()
                        + " | " + store.size() + " opportunities"
                        + " | " + feed.activeCount() + " active BINs"
                        + " | " + (feed.lastScan() == null ? "not scanned" : "scan " + feed.lastScan())));
        if (feed.lastError() != null) {
            source.sendFeedback(Component.literal("[Flipperino] last error: " + feed.lastError()));
        }
    }

    private static void help(FabricClientCommandSource source) {
        source.sendFeedback(Component.literal("[Flipperino] commands:"));
        source.sendFeedback(Component.literal("/flipperino list - open the flip list"));
        source.sendFeedback(Component.literal("/flipperino settings - open filters and scanner settings"));
        source.sendFeedback(Component.literal("/flipperino journal - open the trade journal"));
        source.sendFeedback(Component.literal("/flipperino status - feed/scanner status"));
        source.sendFeedback(Component.literal("/flipperino scan - force a full market scan"));
        source.sendFeedback(Component.literal("/flipperino watch <auctionId> / unwatch <auctionId>"));
        source.sendFeedback(Component.literal("/flipperino dnd - toggle do not disturb"));
        source.sendFeedback(Component.literal("/flipperino help - this list"));
    }
}
