package com.flipperino.ui;

import com.flipperino.alert.AlertFormatter;
import com.flipperino.config.ConfigManager;
import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import com.flipperino.feed.OpportunityFeedClient;
import com.flipperino.feed.OpportunityStore;
import com.flipperino.journal.JournalManager;
import com.flipperino.rest.RestClient;
import com.flipperino.util.Coins;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Sortable flip list with a watchlist filter and drill-down into the explanation panel. */
public final class FlipListScreen extends Screen {
    private static final int ROW_HEIGHT = 22;
    private static final int ROW_TOP = 84;

    private final Screen parent;
    private final OpportunityStore store;
    private final ConfigManager configs;
    private final WatchlistManager watchlist;
    private final JournalManager journal;
    private final RestClient restClient;
    private final Supplier<FeedStatus> status;
    private final OpportunityFeedClient feed;

    private List<Opportunity> view = List.of();
    private OpportunityListModel.Sort sort = OpportunityListModel.Sort.PROFIT;
    private boolean watchlistOnly;
    private long seenVersion = -1;
    private int scroll;
    private String notice;

    public FlipListScreen(
            Screen parent,
            OpportunityStore store,
            ConfigManager configs,
            WatchlistManager watchlist,
            JournalManager journal,
            RestClient restClient,
            Supplier<FeedStatus> status,
            OpportunityFeedClient feed) {
        super(Component.literal("Flipperino flips"));
        this.parent = parent;
        this.store = store;
        this.configs = configs;
        this.watchlist = watchlist;
        this.journal = journal;
        this.restClient = restClient;
        this.status = status;
        this.feed = feed;
    }

    @Override
    protected void init() {
        super.init();
        int contentWidth = Math.min(this.width - 20, 620);
        int left = (this.width - contentWidth) / 2;
        int gap = 4;
        int buttonWidth = Math.max(50, (contentWidth - gap * 4) / 5);

        addRenderableWidget(Button.builder(Component.literal("Sort"), button -> {
                    sort = sort.next();
                    rebuildView();
                })
                .bounds(left, 44, buttonWidth, 18)
                .build());
        addRenderableWidget(Button.builder(watchlistLabel(), button -> {
                    watchlistOnly = !watchlistOnly;
                    button.setMessage(watchlistLabel());
                    rebuildView();
                })
                .bounds(left + buttonWidth + gap, 44, buttonWidth, 18)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Reload"), button -> refresh())
                .bounds(left + (buttonWidth + gap) * 2, 44, buttonWidth, 18)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Config"), button ->
                        this.minecraft.setScreenAndShow(new ConfigScreen(this, configs, feed)))
                .bounds(left + (buttonWidth + gap) * 3, 44, buttonWidth, 18)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Close"), button -> close())
                .bounds(left + (buttonWidth + gap) * 4, 44, buttonWidth, 18)
                .build());

        rebuildView();
    }

    @Override
    public void tick() {
        super.tick();
        if (store.version() != seenVersion) {
            rebuildView();
        }
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            float delta) {
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        int contentWidth = Math.min(this.width - 20, 620);
        int left = (this.width - contentWidth) / 2;
        int right = left + contentWidth;
        int labelColor = 0xFFAAAAAA;
        int white = 0xFFFFFFFF;

        extractor.centeredText(this.font, this.title, this.width / 2, 10, white);
        String statusLine = "Feed: " + status.get().label()
                + " | " + view.size() + " shown"
                + " | sort " + sort.label()
                + " | watchlist " + watchlist.size();
        extractor.centeredText(this.font, Component.literal(statusLine), this.width / 2, 26, 0xFFAAAAAA);

        int watchX = right - 26;
        int endsX = watchX - 50;
        int confX = endsX - 54;
        int profitX = confX - 92;
        boolean compact = contentWidth < 520;
        int marginX = compact ? -1 : confX - 52;
        int buyX = compact ? -1 : profitX - 82;
        int nameX = left + 4;
        int nameWidth = (compact ? profitX : buyX) - nameX - 6;

        extractor.text(this.font, Component.literal("Item"), nameX, 70, labelColor);
        if (buyX >= 0) {
            extractor.text(this.font, Component.literal("Buy"), buyX, 70, labelColor);
        }
        extractor.text(this.font, Component.literal("Profit"), profitX, 70, labelColor);
        if (marginX >= 0) {
            extractor.text(this.font, Component.literal("Margin"), marginX, 70, labelColor);
        }
        extractor.text(this.font, Component.literal("Conf"), confX, 70, labelColor);
        extractor.text(this.font, Component.literal("Ends"), endsX, 70, labelColor);
        extractor.text(this.font, Component.literal("W"), watchX, 70, labelColor);

        int rowCount = (this.height - ROW_TOP - 32) / ROW_HEIGHT;
        if (view.isEmpty()) {
            extractor.centeredText(
                    this.font,
                    Component.literal("No opportunities. Check the feed status, filters, or backend."),
                    this.width / 2,
                    ROW_TOP + 20,
                    0xFFAAAAAA);
        }

        for (int slot = 0; slot < rowCount; slot++) {
            int index = scroll + slot;
            if (index >= view.size()) {
                break;
            }
            Opportunity opportunity = view.get(index);
            int y = ROW_TOP + slot * ROW_HEIGHT;
            boolean hovered = mouseX >= left && mouseX <= right && mouseY >= y && mouseY < y + ROW_HEIGHT;
            if (hovered) {
                extractor.fill(left, y, right, y + ROW_HEIGHT - 1, 0x30FFFFFF);
            }

            String name = truncate(opportunity.item().name(), nameWidth);
            if (compact) {
                name = truncate(opportunity.item().name() + " | "
                        + Coins.compact(opportunity.buyPrice()), nameWidth);
            }
            int confidenceColor = switch (opportunity.confidence()) {
                case "high" -> 0xFF55FF55;
                case "med" -> 0xFFFFAA00;
                default -> 0xFFFF5555;
            };
            extractor.text(this.font, Component.literal(name), nameX, y + 7, 0xFFFFFFFF);
            if (buyX >= 0) {
                extractor.text(this.font, Component.literal(Coins.compact(opportunity.buyPrice())),
                        buyX, y + 7, 0xFFDDDDDD);
            }
            extractor.text(this.font, Component.literal((opportunity.netProfit() < 0 ? "-" : "+")
                            + Coins.compact(Math.abs(opportunity.netProfit()))),
                    profitX, y + 7, opportunity.netProfit() >= 0 ? 0xFF55FF55 : 0xFFFF5555);
            if (marginX >= 0) {
                extractor.text(this.font, Component.literal(Math.round(opportunity.margin() * 100) + "%"),
                        marginX, y + 7, 0xFFDDDDDD);
            }
            extractor.text(this.font, Component.literal(opportunity.confidence()),
                    confX, y + 7, confidenceColor);
            extractor.text(this.font, Component.literal(
                            AlertFormatter.remaining(opportunity.endsAtInstant(), Instant.now())),
                    endsX, y + 7, 0xFFDDDDDD);
            boolean watched = watchlist.contains(opportunity.auctionId());
            extractor.text(this.font, Component.literal(watched ? "[+]" : "[ ]"),
                    watchX, y + 7, watched ? 0xFFFFD700 : 0xFF777777);
        }

        if (notice != null) {
            extractor.centeredText(this.font, Component.literal(notice).withStyle(ChatFormatting.RED),
                    this.width / 2, this.height - 16, 0xFFFF5555);
        } else {
            extractor.centeredText(
                    this.font,
                    Component.literal("Click a row for fees, comparables, warnings and reasoning"),
                    this.width / 2,
                    this.height - 16,
                    0xFF888888);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int contentWidth = Math.min(this.width - 20, 620);
        int left = (this.width - contentWidth) / 2;
        int right = left + contentWidth;
        if (event.x() < left || event.x() > right) {
            return false;
        }
        int row = (int) ((event.y() - ROW_TOP) / ROW_HEIGHT);
        if (row < 0 || event.y() < ROW_TOP) {
            return false;
        }
        int index = scroll + row;
        if (index < 0 || index >= view.size()) {
            return false;
        }

        Opportunity opportunity = view.get(index);
        if (event.x() >= right - 40) {
            watchlist.toggle(opportunity.auctionId());
            notice = null;
            return true;
        }
        this.minecraft.setScreenAndShow(new ExplanationScreen(
                this,
                opportunity,
                restClient,
                watchlist,
                journal));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (view.size() <= visibleRows()) {
            return false;
        }
        int max = Math.max(0, view.size() - visibleRows());
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(vertical)));
        return true;
    }

    @Override
    public void onClose() {
        close();
    }

    private void close() {
        this.minecraft.setScreenAndShow(parent);
    }

    private int visibleRows() {
        return Math.max(1, (this.height - ROW_TOP - 32) / ROW_HEIGHT);
    }

    private void rebuildView() {
        seenVersion = store.version();
        view = OpportunityListModel.view(store.all(), sort, watchlistOnly, watchlist.all());
        int max = Math.max(0, view.size() - visibleRows());
        scroll = Math.max(0, Math.min(scroll, max));
    }

    private void refresh() {
        notice = "Refreshing...";
        restClient.fetchOpportunities(result -> {
            if (result.isSuccess()) {
                store.merge(result.value());
                notice = null;
                rebuildView();
            } else {
                notice = result.error();
            }
        });
    }

    private Component watchlistLabel() {
        return Component.literal(watchlistOnly ? "Watch" : "All")
                .withStyle(watchlistOnly ? ChatFormatting.GOLD : ChatFormatting.GRAY);
    }

    private String truncate(String text, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (this.font.width(text) <= maxWidth) {
            return text;
        }
        String result = text;
        while (result.length() > 1 && this.font.width(result + "...") > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "...";
    }
}
