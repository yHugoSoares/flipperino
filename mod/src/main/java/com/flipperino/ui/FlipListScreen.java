package com.flipperino.ui;

import com.flipperino.alert.AlertFormatter;
import com.flipperino.config.ConfigManager;
import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import com.flipperino.feed.OpportunityStore;
import com.flipperino.journal.JournalManager;
import com.flipperino.market.ExplanationProvider;
import com.flipperino.market.FeedControl;
import com.flipperino.util.AuctionIds;
import com.flipperino.util.Coins;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Menu shell with a left navigation rail and a color-coded flip board. */
public final class FlipListScreen extends Screen {
    private static final int MARGIN = 12;
    private static final int ROW_HEIGHT = 23;
    private static final int HEADER_HEIGHT = 30;
    private static final int SIDEBAR = 124;
    private static final int MAX_PANEL = 760;

    private final Screen parent;
    private final OpportunityStore store;
    private final ConfigManager configs;
    private final WatchlistManager watchlist;
    private final JournalManager journal;
    private final ExplanationProvider explanations;
    private final Supplier<FeedStatus> status;
    private final FeedControl feed;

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
            ExplanationProvider explanations,
            Supplier<FeedStatus> status,
            FeedControl feed) {
        super(Component.literal("Flipperino"));
        this.parent = parent;
        this.store = store;
        this.configs = configs;
        this.watchlist = watchlist;
        this.journal = journal;
        this.explanations = explanations;
        this.status = status;
        this.feed = feed;
    }

    private int panelWidth() {
        return Math.min(this.width - MARGIN * 2, MAX_PANEL);
    }

    private int panelX() {
        return (this.width - panelWidth()) / 2;
    }

    private int panelY() {
        return 10;
    }

    private int panelHeight() {
        return this.height - 20;
    }

    private int contentX() {
        return panelX() + SIDEBAR;
    }

    private int contentRight() {
        return panelX() + panelWidth();
    }

    private int contentWidth() {
        return panelWidth() - SIDEBAR;
    }

    private int columnsY() {
        return panelY() + 84;
    }

    private int rowsTop() {
        return columnsY() + 12;
    }

    private int footerY() {
        return panelY() + panelHeight() - 18;
    }

    private int visibleRows() {
        return Math.max(1, (footerY() - 4 - rowsTop()) / ROW_HEIGHT);
    }

    private boolean compact() {
        return contentWidth() < 520;
    }

    @Override
    protected void init() {
        super.init();
        int py = panelY();
        int navX = panelX() + 10;
        int navWidth = SIDEBAR - 20;
        int navY = py + HEADER_HEIGHT + 12;

        addNav(navX, navY, navWidth, "Flips", !watchlistOnly, () -> {
            watchlistOnly = false;
            rebuildView();
            rebuildWidgets();
        });
        addNav(navX, navY + 24, navWidth, "Watched", watchlistOnly, () -> {
            watchlistOnly = true;
            rebuildView();
            rebuildWidgets();
        });
        addNav(navX, navY + 48, navWidth, "Journal", false,
                () -> this.minecraft.setScreenAndShow(new JournalScreen(this, journal)));
        addNav(navX, navY + 72, navWidth, "Settings", false,
                () -> this.minecraft.setScreenAndShow(new ConfigScreen(this, configs, feed)));
        addNav(navX, navY + 96, navWidth, "Help", false,
                () -> this.minecraft.setScreenAndShow(new HelpScreen(this)));

        int x = contentX() + 12;
        int width = contentWidth() - 24;
        int gap = 6;
        int buttonWidth = (width - gap * 3) / 4;
        int y = py + 56;

        addRenderableWidget(new FlatButton(
                x, y, buttonWidth, 18,
                Component.literal("Sort: " + sort.label()),
                this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE,
                () -> {
                    sort = sort.next();
                    rebuildView();
                    rebuildWidgets();
                }));
        addRenderableWidget(new FlatButton(
                x + (buttonWidth + gap), y, buttonWidth, 18,
                Component.literal(watchlistOnly ? "Filter: Watch" : "Filter: All"),
                this.font,
                watchlistOnly ? Theme.BTN_GOLD : Theme.BTN,
                watchlistOnly ? Theme.GOLD : Theme.MUTED,
                watchlistOnly ? Theme.GOLD : Theme.FAINT,
                () -> {
                    watchlistOnly = !watchlistOnly;
                    rebuildView();
                    rebuildWidgets();
                }));
        addRenderableWidget(new FlatButton(
                x + (buttonWidth + gap) * 2, y, buttonWidth, 18,
                Component.literal("Rescan"),
                this.font, Theme.BTN_GREEN, Theme.GREEN, Theme.GREEN,
                this::refresh));
        addRenderableWidget(new FlatButton(
                x + (buttonWidth + gap) * 3, y, buttonWidth, 18,
                Component.literal("Close"),
                this.font, Theme.BTN_RED, Theme.RED, Theme.RED,
                this::close));

        rebuildView();
    }

    private void addNav(
            int x, int y, int width, String label, boolean active, Runnable action) {
        int background = active ? Theme.BTN_BLUE : Theme.BTN;
        int text = active ? Theme.BLUE : Theme.MUTED;
        int accent = active ? Theme.BLUE : Theme.FAINT;
        addRenderableWidget(new FlatButton(
                x, y, width, 20, Component.literal(label),
                this.font, background, text, accent, action));
    }

    @Override
    public void tick() {
        super.tick();
        if (store.version() != seenVersion) {
            rebuildView();
            notice = null;
        }
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            float delta) {
        super.extractRenderState(extractor, mouseX, mouseY, delta);

        Theme.dim(extractor, this.width, this.height);
        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int ph = panelHeight();
        int right = px + pw;
        Theme.panel(extractor, px, py, pw, ph);

        extractor.fill(px + 1, py + 1, right - 1, py + HEADER_HEIGHT, Theme.HEADER);
        extractor.fill(px + 1, py + HEADER_HEIGHT - 1, right - 1, py + HEADER_HEIGHT, Theme.GOLD);

        extractor.text(this.font, Component.literal("FLIPPERINO"), px + 12, py + 7, Theme.GOLD);
        extractor.text(this.font, Component.literal("menu"), px + 12, py + 18, Theme.FAINT);

        FeedStatus feedStatus = status.get();
        String statusText = feedStatus == null ? "unknown" : feedStatus.label();
        int statusColor = feedStatus == null ? Theme.MUTED : Theme.statusColor(feedStatus);
        int statusWidth = this.font.width(statusText) + 16;
        Theme.pill(extractor, this.font, statusText, right - 12 - statusWidth,
                py + 9, statusColor, Theme.withAlpha(statusColor, 28));

        drawSidebar(extractor, px, py, ph);
        drawChips(extractor, py);
        drawColumns(extractor);
        drawRows(extractor, mouseX, mouseY);
        drawScrollbar(extractor);
        drawFooter(extractor);
    }

    private void drawSidebar(GuiGraphicsExtractor extractor, int px, int py, int ph) {
        extractor.fill(px + 1, py + HEADER_HEIGHT, px + SIDEBAR, py + ph - 1, Theme.PANEL_ALT);
        extractor.fill(px + SIDEBAR - 1, py + HEADER_HEIGHT, px + SIDEBAR, py + ph - 1,
                Theme.BORDER);

        int footer = py + ph - 22;
        extractor.text(this.font, Component.literal(watchlist.size() + " watched"),
                px + 12, footer - 12, Theme.GOLD);
        extractor.text(this.font, Component.literal(store.size() + " deals"),
                px + 12, footer, Theme.FAINT);
    }

    private void drawChips(GuiGraphicsExtractor extractor, int py) {
        int cx = contentX();
        int right = contentRight();
        int chipY = py + 35;
        long best = view.isEmpty() ? 0 : view.get(0).netProfit();
        int x = cx + 12;

        x += chip(extractor, x, chipY, view.size() + " deals",
                view.isEmpty() ? Theme.MUTED : Theme.TEXT, Theme.PANEL_ALT) + 4;
        x += chip(extractor, x, chipY,
                "best " + (best >= 0 ? "+" : "-") + Coins.compact(Math.abs(best)),
                Theme.profitColor(best), Theme.PANEL_ALT) + 4;

        String scan = notice != null ? notice : "sort: " + sort.label().toLowerCase();
        int width = this.font.width(scan) + 10;
        extractor.text(this.font, Component.literal(scan), right - 12 - width + 5, chipY + 2,
                Theme.FAINT);
    }

    private int chip(GuiGraphicsExtractor extractor, int x, int y, String text,
                     int color, int background) {
        int width = this.font.width(text) + 12;
        extractor.fill(x, y, x + width, y + 14, background);
        Theme.border(extractor, x, y, width, 14, Theme.BORDER);
        extractor.text(this.font, Component.literal(text), x + 6, y + 3, color);
        return width;
    }

    private void drawColumns(GuiGraphicsExtractor extractor) {
        int cx = contentX();
        int right = contentRight();
        int y = columnsY();
        int nameX = cx + 12;
        int buyX = compact() ? -1 : profitX() - 84;
        int profitX = profitX();
        int marginX = compact() ? -1 : marginX();
        int confX = confX();
        int endsX = endsX();
        int watchX = watchX();

        extractor.fill(cx + 1, y - 2, right - 1, y + 10, Theme.withAlpha(Theme.BORDER, 70));
        extractor.text(this.font, Component.literal("ITEM"), nameX, y, Theme.FAINT);
        if (buyX >= 0) {
            extractor.text(this.font, Component.literal("BUY"), buyX, y, Theme.FAINT);
        }
        extractor.text(this.font, Component.literal("PROFIT"), profitX, y, Theme.FAINT);
        if (marginX >= 0) {
            extractor.text(this.font, Component.literal("MARGIN"), marginX, y, Theme.FAINT);
        }
        extractor.text(this.font, Component.literal("CONF"), confX, y, Theme.FAINT);
        extractor.text(this.font, Component.literal("ENDS"), endsX, y, Theme.FAINT);
        extractor.centeredText(this.font, Component.literal("OPEN"), openX() + 21, y,
                Theme.FAINT);
    }

    private void drawRows(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        int cx = contentX();
        int cw = contentWidth();
        int right = contentRight();
        int nameX = cx + 12;
        int buyX = compact() ? -1 : profitX() - 84;
        int profitX = profitX();
        int marginX = compact() ? -1 : marginX();
        int confX = confX();
        int endsX = endsX();
        int watchX = watchX();
        int nameWidth = (buyX >= 0 ? buyX : profitX) - nameX - 10;

        if (view.isEmpty()) {
            int mid = cx + cw / 2;
            extractor.centeredText(this.font, Component.literal("NO FLIPS YET"),
                    mid, rowsTop() + 26, Theme.GOLD);
            extractor.centeredText(this.font,
                    Component.literal("Sold history warms up while the scanner runs."),
                    mid, rowsTop() + 42, Theme.MUTED);
            extractor.centeredText(this.font,
                    Component.literal("Try Rescan, or loosen filters in Settings."),
                    mid, rowsTop() + 54, Theme.FAINT);
            return;
        }

        for (int slot = 0; slot < visibleRows(); slot++) {
            int index = scroll + slot;
            if (index >= view.size()) {
                break;
            }
            Opportunity opportunity = view.get(index);
            int y = rowsTop() + slot * ROW_HEIGHT;
            boolean hovered = mouseX >= cx + 1 && mouseX <= right - 1
                    && mouseY >= y && mouseY < y + ROW_HEIGHT;
            int base = slot % 2 == 0 ? Theme.ROW_A : Theme.ROW_B;
            extractor.fill(cx + 1, y, right - 1, y + ROW_HEIGHT - 1,
                    hovered ? Theme.lighten(base, 0.09f) : base);
            extractor.fill(cx + 1, y, cx + 4, y + ROW_HEIGHT - 1,
                    Theme.confidenceColor(opportunity.confidence()));
            if (hovered) {
                Theme.border(extractor, cx + 1, y, cw - 2, ROW_HEIGHT - 1, Theme.BORDER_LIGHT);
            }

            int profitColor = Theme.profitColor(opportunity.netProfit());
            extractor.text(this.font,
                    Component.literal(truncate(opportunity.item().name(), nameWidth)),
                    nameX, y + 7, Theme.TEXT);
            if (buyX >= 0) {
                extractor.text(this.font,
                        Component.literal(Coins.compact(opportunity.buyPrice())),
                        buyX, y + 7, Theme.MUTED);
            }
            extractor.text(this.font,
                    Component.literal((opportunity.netProfit() >= 0 ? "+" : "-")
                            + Coins.compact(Math.abs(opportunity.netProfit()))),
                    profitX, y + 7, profitColor);
            if (marginX >= 0) {
                extractor.text(this.font,
                        Component.literal(Math.round(opportunity.margin() * 100) + "%"),
                        marginX, y + 7, marginColor(opportunity.margin()));
            }

            String conf = opportunity.confidence();
            int confWidth = this.font.width(conf) + 10;
            extractor.fill(confX - 3, y + 5, confX - 3 + confWidth, y + 18,
                    Theme.confidenceBackground(conf));
            Theme.border(extractor, confX - 3, y + 5, confWidth, 13,
                    Theme.withAlpha(Theme.confidenceColor(conf), 110));
            extractor.text(this.font, Component.literal(conf), confX + 2, y + 8,
                    Theme.confidenceColor(conf));

            extractor.text(this.font,
                    Component.literal(AlertFormatter.remaining(
                            opportunity.endsAtInstant(), Instant.now())),
                    endsX, y + 7, Theme.MUTED);

            int openX = openX();
            extractor.fill(openX, y + 4, openX + 42, y + 20, Theme.BTN_GREEN);
            Theme.border(extractor, openX, y + 4, 42, 16, Theme.GREEN);
            extractor.centeredText(this.font, Component.literal("OPEN"),
                    openX + 21, y + 8, Theme.GREEN);

            boolean watched = watchlist.contains(opportunity.auctionId());
            extractor.fill(watchX, y + 4, watchX + 18, y + 20,
                    watched ? Theme.BTN_GOLD : Theme.BTN);
            Theme.border(extractor, watchX, y + 4, 18, 16,
                    watched ? Theme.GOLD : Theme.BORDER);
            if (watched) {
                extractor.centeredText(this.font, Component.literal("*"),
                        watchX + 9, y + 8, Theme.GOLD);
            }
        }
    }

    private void drawScrollbar(GuiGraphicsExtractor extractor) {
        int right = contentRight();
        int rows = visibleRows();
        if (view.size() <= rows) {
            return;
        }
        int trackX = right - 6;
        int top = rowsTop();
        int bottom = footerY() - 4;
        extractor.fill(trackX, top, trackX + 3, bottom, Theme.withAlpha(Theme.BORDER, 150));
        int thumbHeight = Math.max(16, (bottom - top) * rows / view.size());
        int maxScroll = Math.max(1, view.size() - rows);
        int offset = (bottom - top - thumbHeight) * scroll / maxScroll;
        extractor.fill(trackX, top + offset, trackX + 3, top + offset + thumbHeight,
                Theme.BORDER_LIGHT);
    }

    private void drawFooter(GuiGraphicsExtractor extractor) {
        int cx = contentX();
        int right = contentRight();
        int y = footerY();
        extractor.fill(cx + 1, y - 3, right - 1, y - 2, Theme.withAlpha(Theme.BORDER, 120));
        if (notice != null) {
            extractor.text(this.font, Component.literal(notice), cx + 12, y, Theme.GOLD);
        } else {
            extractor.text(this.font, Component.literal("Click a row for reasoning and actions"),
                    cx + 12, y, Theme.FAINT);
        }
        String counts = view.size() + " shown / " + store.size() + " total";
        extractor.text(this.font, Component.literal(counts),
                right - 12 - this.font.width(counts), y, Theme.FAINT);
    }

    private int marginColor(double margin) {
        if (margin >= 0.20) {
            return Theme.GREEN;
        }
        if (margin >= 0.10) {
            return Theme.ORANGE;
        }
        return Theme.MUTED;
    }

    private int profitX() {
        return compact() ? confX() - 84 : marginX() - 84;
    }

    private int marginX() {
        return confX() - 52;
    }

    private int confX() {
        return endsX() - 60;
    }

    private int openX() {
        return watchX() - 46;
    }

    private int endsX() {
        return openX() - 58;
    }

    private int watchX() {
        return contentRight() - 32;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int cx = contentX();
        int right = contentRight();
        if (event.x() < cx + 1 || event.x() > right - 1) {
            return false;
        }
        int row = (int) ((event.y() - rowsTop()) / ROW_HEIGHT);
        if (row < 0 || event.y() < rowsTop() || row >= visibleRows()) {
            return false;
        }
        int index = scroll + row;
        if (index < 0 || index >= view.size()) {
            return false;
        }

        Opportunity opportunity = view.get(index);
        if (event.x() >= openX() && event.x() <= openX() + 42) {
            if (!AuctionIds.isValid(opportunity.auctionId())) {
                notice = "Invalid auction id";
                return true;
            }
            if (this.minecraft.player != null) {
                clickCommandAction(this.minecraft.player,
                        "/flipperino open " + opportunity.auctionId(), this);
            }
            return true;
        }
        if (event.x() >= watchX() - 2 && event.x() <= watchX() + 20) {
            watchlist.toggle(opportunity.auctionId());
            notice = null;
            return true;
        }
        this.minecraft.setScreenAndShow(new ExplanationScreen(
                this,
                opportunity,
                explanations,
                watchlist,
                journal,
                feed::isActive));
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

    private void rebuildView() {
        seenVersion = store.version();
        view = OpportunityListModel.view(store.all(), sort, watchlistOnly, watchlist.all());
        int max = Math.max(0, view.size() - visibleRows());
        scroll = Math.max(0, Math.min(scroll, max));
    }

    private void refresh() {
        notice = "Scanning...";
        feed.refreshNow();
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
