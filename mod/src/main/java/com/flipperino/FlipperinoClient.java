package com.flipperino;

import com.flipperino.alert.AlertManager;
import com.flipperino.config.ConfigManager;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.OpportunityStore;
import com.flipperino.journal.JournalManager;
import com.flipperino.market.FeedControl;
import com.flipperino.market.LocalMarketFeed;
import com.flipperino.market.LocalSalesStore;
import com.flipperino.ui.ChatCards;
import com.flipperino.ui.ConfigScreen;
import com.flipperino.ui.ConnectionHud;
import com.flipperino.ui.ExplanationScreen;
import com.flipperino.ui.FlipListScreen;
import com.flipperino.ui.JournalScreen;
import com.flipperino.ui.MinecraftAlertSink;
import com.flipperino.ui.WatchlistManager;
import com.flipperino.util.AuctionIds;
import java.util.concurrent.Executor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.ChatFormatting;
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
    private static volatile Screen pendingScreen;

    @Override
    public void onInitializeClient() {
        String version = FabricLoader.getInstance()
                .getModContainer(MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("dev");

        ConfigManager configs = ConfigManager.defaultConfig();
        Executor clientThread = task -> Minecraft.getInstance().execute(task);
        MinecraftAlertSink sink = new MinecraftAlertSink(configs::get);
        AlertManager alerts = new AlertManager(configs::get, sink);
        OpportunityStore store = new OpportunityStore();
        LocalSalesStore salesStore = new LocalSalesStore(
                FabricLoader.getInstance().getConfigDir().resolve("flipperino-sales.json"));

        LocalMarketFeed feed = new LocalMarketFeed(
                configs::get,
                clientThread,
                alerts::onStatus,
                opportunities -> {
                    store.replace(opportunities);
                    alerts.onSnapshot(opportunities);
                },
                salesStore,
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

        // A client command executes while the chat screen is still open. Opening a screen directly
        // there is overwritten when chat closes; wait one tick for client.screen to clear.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Screen next = pendingScreen;
            if (next != null && client.gui.screen() == null) {
                pendingScreen = null;
                client.setScreenAndShow(next);
            }
        });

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
                            queueScreen(new ConfigScreen(null, configs, feed));
                            return 1;
                        }))
                        .then(ClientCommands.literal("journal").executes(context -> {
                            queueScreen(new JournalScreen(null, journal));
                            return 1;
                        }))
                        .then(ClientCommands.literal("why")
                                .then(ClientCommands.argument("auction", StringArgumentType.word())
                                        .executes(context -> {
                                            String id = StringArgumentType.getString(context, "auction");
                                            var opportunity = store.find(id);
                                            if (opportunity == null) {
                                                context.getSource().sendError(ChatCards.line(
                                                        "auction not in the current list",
                                                        ChatFormatting.RED));
                                                return 0;
                                            }
                                            queueScreen(new ExplanationScreen(
                                                    null,
                                                    opportunity,
                                                    feed,
                                                    watchlist,
                                                    journal,
                                                    feed::isActive));
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("open")
                                .then(ClientCommands.argument("auction", StringArgumentType.word())
                                        .executes(context -> {
                                            String id = StringArgumentType.getString(context, "auction");
                                            if (!AuctionIds.isValid(id)) {
                                                context.getSource().sendError(Component.literal(
                                                        "[Flipperino] invalid auction id"));
                                                return 0;
                                            }
                                            if (!feed.isActive(id)) {
                                                context.getSource().sendError(Component.literal(
                                                        "[Flipperino] auction is no longer active"));
                                                return 0;
                                            }
                                            if (context.getSource().getPlayer() == null) {
                                                context.getSource().sendError(Component.literal(
                                                        "[Flipperino] join a world first"));
                                                return 0;
                                            }
                                            context.getSource().getPlayer().connection
                                                    .sendCommand("viewauction " + id);
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("status").executes(context -> {
                            status(context.getSource(), feed, store);
                            return 1;
                        }))
                        .then(ClientCommands.literal("scan").executes(context -> {
                            feed.refreshNow();
                            context.getSource().sendFeedback(
                                    ChatCards.line("full scan requested", ChatFormatting.GREEN));
                            return 1;
                        }))
                        .then(ClientCommands.literal("dnd").executes(context -> {
                            FlipperinoConfig config = configs.get();
                            config.doNotDisturb = !config.doNotDisturb;
                            configs.save();
                            context.getSource().sendFeedback(ChatCards.line(
                                    "do not disturb " + (config.doNotDisturb ? "ON" : "OFF"),
                                    config.doNotDisturb
                                            ? ChatFormatting.RED
                                            : ChatFormatting.GREEN));
                            return 1;
                        }))
                        .then(ClientCommands.literal("watch")
                                .then(ClientCommands.argument("auction", StringArgumentType.word())
                                        .executes(context -> {
                                            String id = StringArgumentType.getString(context, "auction");
                                            if (!AuctionIds.isValid(id)) {
                                                context.getSource().sendError(Component.literal(
                                                        "[Flipperino] invalid auction id"));
                                                return 0;
                                            }
                                            if (!watchlist.contains(id)) {
                                                watchlist.toggle(id);
                                            }
                                            context.getSource().sendFeedback(
                                                    ChatCards.line("watching " + id,
                                                            ChatFormatting.GOLD));
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("unwatch")
                                .then(ClientCommands.argument("auction", StringArgumentType.word())
                                        .executes(context -> {
                                            String id = StringArgumentType.getString(context, "auction");
                                            if (!AuctionIds.isValid(id)) {
                                                context.getSource().sendError(Component.literal(
                                                        "[Flipperino] invalid auction id"));
                                                return 0;
                                            }
                                            if (watchlist.contains(id)) {
                                                watchlist.toggle(id);
                                            }
                                            context.getSource().sendFeedback(
                                                    ChatCards.line("stopped watching " + id,
                                                            ChatFormatting.GRAY));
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
        queueScreen(new FlipListScreen(
                null,
                store,
                configs,
                watchlist,
                journal,
                feed,
                feed::status,
                feed));
    }

    private static void queueScreen(Screen screen) {
        pendingScreen = screen;
    }

    private static void status(
            FabricClientCommandSource source,
            LocalMarketFeed feed,
            OpportunityStore store) {
        source.sendFeedback(ChatCards.prefix()
                .append(Component.literal("scanner ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(feed.status().label())
                        .withStyle(feed.status() == com.flipperino.feed.FeedStatus.CONNECTED
                                ? ChatFormatting.GREEN
                                : ChatFormatting.YELLOW)));
        source.sendFeedback(ChatCards.prefix()
                .append(Component.literal(store.size() + " deals").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("  ·  " + feed.activeCount() + " active BINs")
                        .withStyle(ChatFormatting.GRAY))
                .append(Component.literal("  ·  " + feed.salesCount() + " local sales")
                        .withStyle(ChatFormatting.GRAY)));
        if (feed.lastScan() != null) {
            source.sendFeedback(ChatCards.line("last scan " + feed.lastScan(),
                    ChatFormatting.DARK_GRAY));
        }
        if (feed.lastError() != null) {
            source.sendFeedback(ChatCards.line("last error: " + feed.lastError(),
                    ChatFormatting.RED));
        }
    }

    private static void help(FabricClientCommandSource source) {
        source.sendFeedback(ChatCards.prefix()
                .append(Component.literal("COMMANDS").withStyle(
                        ChatFormatting.GOLD, ChatFormatting.BOLD)));
        source.sendFeedback(ChatCards.commandHelp("/flipperino", "open the flip menu"));
        source.sendFeedback(ChatCards.commandHelp("/flipperino list", "open the flip menu"));
        source.sendFeedback(ChatCards.commandHelp("/flipperino settings", "scanner and filters"));
        source.sendFeedback(ChatCards.commandHelp("/flipperino journal", "trade journal"));
        source.sendFeedback(ChatCards.commandHelp("/flipperino why <id>", "valuation breakdown"));
        source.sendFeedback(ChatCards.commandHelp("/flipperino open <id>", "open an active auction"));
        source.sendFeedback(ChatCards.commandHelp("/flipperino watch <id>", "toggle watchlist"));
        source.sendFeedback(ChatCards.commandHelp("/flipperino status", "scanner status"));
        source.sendFeedback(ChatCards.commandHelp("/flipperino scan", "force a full scan"));
        source.sendFeedback(ChatCards.commandHelp("/flipperino dnd", "toggle do not disturb"));
    }
}
