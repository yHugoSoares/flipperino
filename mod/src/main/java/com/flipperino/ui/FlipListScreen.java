package com.flipperino.ui;

import com.flipperino.alert.AlertFormatter;
import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import com.flipperino.journal.TradeFees;
import com.flipperino.market.OpportunityFilter;
import com.flipperino.rest.ValuationExplanation;
import com.flipperino.util.Coins;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Main screen: tabs, a sortable flip list, a filter bar and an inline detail panel. */
public final class FlipListScreen extends Screen {
    private static final int PANEL_MARGIN = 12;
    private static final int ROW_HEIGHT = 20;
    private static final int HEADER_HEIGHT = 34;
    private static final int FILTER_HEIGHT = 24;
    private static final long[] PROFIT_STEPS = {0L, 100_000L, 500_000L, 1_000_000L, 5_000_000L};
    private static final long[] CAP_STEPS = {0L, 10_000_000L, 50_000_000L, 100_000_000L, 500_000_000L};
    private static final String[] CATEGORY_STEPS = {
            "", "ACCESSORY", "PET", "DRILL", "MINING_ARMOR",
            "FORAGING_TOOL", "FORAGING_ARMOR", "FISHING", "DUNGEON_WEAPON"
    };

    private final UiContext context;
    private final boolean watchlistOnly;

    private List<Opportunity> view = List.of();
    private OpportunityListModel.Sort sort;
    private long seenVersion = -1;
    private int scroll;
    private String selectedId;
    private ValuationExplanation explanation;
    private String explanationError;
    private String loadedId;
    private boolean loading;

    private FlatButton profitFilter;
    private FlatButton confidenceFilter;
    private FlatButton capFilter;
    private FlatButton categoryFilter;
    private FlatButton viewButton;
    private FlatButton watchButton;
    private FlatButton logButton;
    private FlatButton fullButton;

    public FlipListScreen(UiContext context, boolean watchlistOnly) {
        super(Component.translatable(watchlistOnly
                ? "flipperino.screen.watchlist"
                : "flipperino.screen.flips"));
        this.context = context;
        this.watchlistOnly = watchlistOnly;
        this.sort = OpportunityListModel.Sort.fromKey(context.configs().get().sort);
    }

    private int panelX() {
        return PANEL_MARGIN;
    }

    private int panelY() {
        return Tabs.contentTop() + 2;
    }

    private int panelWidth() {
        return this.width - PANEL_MARGIN * 2;
    }

    private int panelHeight() {
        return this.height - panelY() - 8;
    }

    private int panelRight() {
        return panelX() + panelWidth();
    }

    private boolean split() {
        return this.width >= 720 && this.height >= 300;
    }

    private int listWidth() {
        return split() ? (int) (panelWidth() * 0.56) : panelWidth();
    }

    private int headerBottom() {
        return panelY() + HEADER_HEIGHT;
    }

    private boolean stale() {
        FeedStatus status = context.feed().status();
        Instant lastScan = context.feed().lastScan();
        if (status != FeedStatus.CONNECTED || lastScan == null) {
            return true;
        }
        long limit = Math.max(180L, context.configs().get().scanIntervalSeconds * 3L);
        return Duration.between(lastScan, Instant.now()).getSeconds() > limit;
    }

    private int bannerHeight() {
        return stale() ? 18 : 0;
    }

    private int contentTop() {
        return headerBottom() + bannerHeight();
    }

    private int filterY() {
        return panelY() + panelHeight() - FILTER_HEIGHT - 2;
    }

    private int rowsTop() {
        return contentTop() + 13;
    }

    private int visibleRows() {
        return Math.max(1, (filterY() - rowsTop() - 2) / ROW_HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        Theme.setColorblind(context.configs().get().colorblind);
        Tabs.add(this, this.font, context,
                watchlistOnly ? Tabs.Tab.WATCHLIST : Tabs.Tab.FLIPS,
                widget -> this.addRenderableWidget(widget));

        int gap = 4;
        int filterWidth = Math.max(140, listWidth() - 24);
        int buttonWidth = (filterWidth - gap * 3) / 4;
        int y = filterY();
        profitFilter = addRenderableWidget(new FlatButton(
                panelX() + 12, y, buttonWidth, 18, profitLabel(),
                this.font, Theme.BTN, Theme.MUTED, Theme.FAINT,
                () -> {
                    cycleProfit();
                    profitFilter.setMessage(profitLabel());
                    applyFilter();
                }));
        confidenceFilter = addRenderableWidget(new FlatButton(
                panelX() + 12 + (buttonWidth + gap), y, buttonWidth, 18,
                confidenceLabel(), this.font, Theme.BTN, Theme.MUTED, Theme.FAINT,
                () -> {
                    cycleConfidence();
                    confidenceFilter.setMessage(confidenceLabel());
                    applyFilter();
                }));
        capFilter = addRenderableWidget(new FlatButton(
                panelX() + 12 + (buttonWidth + gap) * 2, y, buttonWidth, 18,
                capLabel(), this.font, Theme.BTN, Theme.MUTED, Theme.FAINT,
                () -> {
                    cycleCap();
                    capFilter.setMessage(capLabel());
                    applyFilter();
                }));
        categoryFilter = addRenderableWidget(new FlatButton(
                panelX() + 12 + (buttonWidth + gap) * 3, y, buttonWidth, 18,
                categoryLabel(), this.font, Theme.BTN, Theme.MUTED, Theme.FAINT,
                () -> {
                    cycleCategory();
                    categoryFilter.setMessage(categoryLabel());
                    applyFilter();
                }));

        int detailX = panelX() + listWidth() + 1;
        int detailW = panelRight() - detailX;
        int actionGap = 4;
        int actionWidth = (detailW - 20 - actionGap * 3) / 4;
        int actionY = filterY();
        viewButton = addRenderableWidget(new FlatButton(
                detailX + 10, actionY, actionWidth, 18,
                Component.translatable("flipperino.action.view"),
                this.font, Theme.BTN_GREEN, Theme.GREEN, Theme.GREEN, this::viewSelected));
        watchButton = addRenderableWidget(new FlatButton(
                detailX + 10 + (actionWidth + actionGap), actionY, actionWidth, 18,
                watchLabel(), this.font, Theme.BTN_GOLD, Theme.GOLD, Theme.GOLD,
                this::toggleWatch));
        logButton = addRenderableWidget(new FlatButton(
                detailX + 10 + (actionWidth + actionGap) * 2, actionY, actionWidth, 18,
                Component.translatable("flipperino.action.log_buy"),
                this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE, this::logSelected));
        fullButton = addRenderableWidget(new FlatButton(
                detailX + 10 + (actionWidth + actionGap) * 3, actionY, actionWidth, 18,
                Component.translatable("flipperino.action.full"),
                this.font, Theme.BTN, Theme.TEXT, Theme.FAINT, this::openFull));

        rebuildView();
    }

    @Override
    public void tick() {
        super.tick();
        if (context.store().version() != seenVersion) {
            rebuildView();
        }
        updateActions();
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            float delta) {
        Theme.setColorblind(context.configs().get().colorblind);
        Tabs.drawBackdrop(extractor, this.width, this.height);

        int x = panelX();
        int y = panelY();
        int w = panelWidth();
        int h = panelHeight();
        int right = panelRight();
        Theme.panel(extractor, x, y, w, h);
        extractor.fill(x + 1, y + 1, right - 1, y + HEADER_HEIGHT, Theme.HEADER);
        extractor.fill(x + 1, y + HEADER_HEIGHT - 1, right - 1, y + HEADER_HEIGHT, Theme.GOLD);

        super.extractRenderState(extractor, mouseX, mouseY, delta);
        extractor.text(this.font, Component.translatable(watchlistOnly
                        ? "flipperino.screen.watchlist"
                        : "flipperino.screen.flips"),
                x + 10, y + 6, Theme.GOLD);
        extractor.text(this.font,
                Component.translatable("flipperino.flips.count", view.size(),
                        context.store().size(), context.watchlist().size()),
                x + 10, y + 16, Theme.FAINT);

        drawStatus(extractor, right);
        if (stale()) {
            drawBanner(extractor, x, y, w);
        }

        drawList(extractor, mouseX, mouseY);
        if (split()) {
            drawDivider(extractor);
            drawDetail(extractor);
        } else {
            for (var widget : List.of(viewButton, watchButton, logButton, fullButton)) {
                widget.visible = false;
            }
        }
        drawFilterLabels(extractor);
    }

    private void drawStatus(GuiGraphicsExtractor extractor, int right) {
        FeedStatus status = context.feed().status();
        int color = Theme.statusColor(status);
        String label = Component.translatable(
                "flipperino.status." + status.name().toLowerCase()).getString();
        Instant lastScan = context.feed().lastScan();
        String age = lastScan == null ? "-" : relative(lastScan);
        String text = label + " · " + age;
        int width = this.font.width(text) + 12;
        int x = right - 12 - width;
        Theme.pill(extractor, this.font, text, x, panelY() + 7, color,
                Theme.withAlpha(color, 28));
    }

    private void drawBanner(GuiGraphicsExtractor extractor, int x, int y, int w) {
        int bannerY = y + HEADER_HEIGHT;
        extractor.fill(x + 1, bannerY, x + w - 1, bannerY + 18, Theme.ORANGE_DARK);
        extractor.fill(x + 1, bannerY, x + 3, bannerY + 18, Theme.ORANGE);
        extractor.text(this.font,
                Component.translatable("flipperino.banner.stale"),
                x + 10, bannerY + 5, Theme.ORANGE);
    }

    private void drawDivider(GuiGraphicsExtractor extractor) {
        int x = panelX() + listWidth();
        extractor.fill(x, contentTop(), x + 1, filterY() - 2, Theme.BORDER);
    }

    private void drawList(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        int x = panelX();
        int width = listWidth();
        int right = x + width;

        int openX = right - 46;
        int ageX = openX - 46;
        int confX = ageX - 44;
        int marginX = confX - 56;
        int profitX = marginX - 72;
        int priceX = profitX - 64;
        int nameX = x + 8;
        int nameWidth = priceX - nameX - 8;

        int headerY = contentTop() + 2;
        extractor.fill(x + 1, contentTop(), right - 1, contentTop() + 12,
                Theme.withAlpha(Theme.BORDER, 70));
        column(extractor, "flipperino.column.item", nameX, headerY, nameWidth,
                OpportunityListModel.Sort.NAME);
        column(extractor, "flipperino.column.price", priceX, headerY, 56,
                OpportunityListModel.Sort.PRICE);
        column(extractor, "flipperino.column.profit", profitX, headerY, 64,
                OpportunityListModel.Sort.PROFIT);
        column(extractor, "flipperino.column.margin", marginX, headerY, 46,
                OpportunityListModel.Sort.MARGIN);
        column(extractor, "flipperino.column.conf", confX, headerY, 38,
                OpportunityListModel.Sort.CONFIDENCE);
        column(extractor, "flipperino.column.age", ageX, headerY, 40,
                OpportunityListModel.Sort.AGE);

        if (view.isEmpty()) {
            int mid = x + width / 2;
            extractor.centeredText(this.font, Component.translatable("flipperino.empty.title"),
                    mid, rowsTop() + 22, Theme.GOLD);
            extractor.centeredText(this.font, Component.translatable("flipperino.empty.hint"),
                    mid, rowsTop() + 38, Theme.MUTED);
            return;
        }

        for (int slot = 0; slot < visibleRows(); slot++) {
            int index = scroll + slot;
            if (index >= view.size()) {
                break;
            }
            Opportunity opportunity = view.get(index);
            int rowY = rowsTop() + slot * ROW_HEIGHT;
            boolean hovered = mouseX >= x + 1 && mouseX <= right - 1
                    && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
            boolean selected = opportunity.auctionId().equals(selectedId);
            int base = slot % 2 == 0 ? Theme.ROW_A : Theme.ROW_B;
            if (selected) {
                base = Theme.BTN_BLUE;
            }
            extractor.fill(x + 1, rowY, right - 1, rowY + ROW_HEIGHT - 1,
                    hovered ? Theme.lighten(base, 0.08f) : base);
            extractor.fill(x + 1, rowY, x + 4, rowY + ROW_HEIGHT - 1,
                    Theme.confidenceColor(opportunity.confidence()));

            extractor.text(this.font,
                    Component.literal(truncate(opportunity.item().name(), nameWidth)),
                    nameX, rowY + 6, Theme.TEXT);
            extractor.text(this.font,
                    Component.literal(Coins.compact(opportunity.buyPrice())),
                    priceX, rowY + 6, Theme.MUTED);
            extractor.text(this.font,
                    Component.literal(signed(opportunity.netProfit())),
                    profitX, rowY + 6, Theme.profitColor(opportunity.netProfit()));
            extractor.text(this.font,
                    Component.literal(Math.round(opportunity.margin() * 100) + "%"),
                    marginX, rowY + 6, marginColor(opportunity.margin()));
            extractor.text(this.font,
                    Component.translatable(confidenceKey(opportunity.confidence())),
                    confX, rowY + 6, Theme.confidenceColor(opportunity.confidence()));
            extractor.text(this.font,
                    Component.literal(dataAge(opportunity)),
                    ageX, rowY + 6, Theme.FAINT);

            extractor.fill(openX, rowY + 3, openX + 40, rowY + 17, Theme.BTN_GREEN);
            Theme.border(extractor, openX, rowY + 3, 40, 14, Theme.GREEN);
            extractor.centeredText(this.font,
                    Component.translatable("flipperino.action.open"), openX + 20,
                    rowY + 6, Theme.GREEN);
        }

        if (view.size() > visibleRows()) {
            drawScrollbar(extractor, right);
        }
    }

    private void column(
            GuiGraphicsExtractor extractor,
            String key,
            int x,
            int y,
            int width,
            OpportunityListModel.Sort columnSort) {
        boolean active = sort == columnSort;
        extractor.text(this.font, Component.translatable(key), x, y,
                active ? Theme.GOLD : Theme.FAINT);
        if (active) {
            extractor.fill(x, y + 9, x + Math.min(width, this.font.width(
                    Component.translatable(key))) , y + 10, Theme.GOLD);
        }
    }

    private void drawScrollbar(GuiGraphicsExtractor extractor, int right) {
        int trackX = right - 4;
        int top = rowsTop();
        int bottom = filterY() - 4;
        extractor.fill(trackX, top, trackX + 2, bottom, Theme.withAlpha(Theme.BORDER, 150));
        int thumb = Math.max(14, (bottom - top) * visibleRows() / view.size());
        int maxScroll = Math.max(1, view.size() - visibleRows());
        int offset = (bottom - top - thumb) * scroll / maxScroll;
        extractor.fill(trackX, top + offset, trackX + 2, top + offset + thumb,
                Theme.BORDER_LIGHT);
    }

    private void drawFilterLabels(GuiGraphicsExtractor extractor) {
        extractor.fill(panelX() + 1, filterY() - 3,
                panelX() + listWidth() - 1, filterY() - 2,
                Theme.withAlpha(Theme.BORDER, 110));
    }

    private void drawDetail(GuiGraphicsExtractor extractor) {
        int x = panelX() + listWidth() + 1;
        int y = contentTop();
        int width = panelRight() - x;
        Opportunity opportunity = selected();
        if (opportunity == null) {
            extractor.centeredText(this.font,
                    Component.translatable("flipperino.detail.select"), x + width / 2,
                    y + 40, Theme.FAINT);
            return;
        }

        AlertViewModel model = AlertViewModel.from(opportunity, Instant.now());
        int left = x + 10;
        int right = x + width - 10;
        int line = y + 6;

        extractor.text(this.font,
                Component.literal(truncate(opportunity.item().name(), right - left)),
                left, line, Theme.GOLD);
        line += 12;
        extractor.text(this.font,
                Component.literal(opportunity.item().itemId() + " · "
                        + opportunity.item().tier() + " · "
                        + opportunity.item().category()),
                left, line, Theme.FAINT);
        line += 16;

        extractor.text(this.font, Component.literal(signed(opportunity.netProfit())),
                left, line, Theme.profitColor(opportunity.netProfit()));
        extractor.text(this.font,
                Component.translatable("flipperino.detail.margin",
                        Math.round(opportunity.margin() * 100) + "%"),
                left + 78, line, Theme.MUTED);
        Theme.pill(extractor, this.font,
                Component.translatable(confidenceKey(opportunity.confidence())).getString(),
                right - 52, line - 1, Theme.confidenceColor(opportunity.confidence()),
                Theme.confidenceBackground(opportunity.confidence()));
        line += 16;

        line = detailRow(extractor, left, right, line, "flipperino.detail.buy",
                exact(opportunity.buyPrice()), Theme.TEXT);
        line = detailRow(extractor, left, right, line, "flipperino.detail.resale",
                Coins.compact(model.resaleLow()) + " / "
                        + Coins.compact(model.resaleMedian()) + " / "
                        + Coins.compact(model.resaleHigh()),
                Theme.BLUE);
        line = detailRow(extractor, left, right, line, "flipperino.detail.net",
                signed(model.profitLow()) + " to " + signed(model.profitHigh()),
                Theme.profitColor(model.profitMedian()));
        line = detailRow(extractor, left, right, line, "flipperino.detail.fees",
                Coins.compact(model.listingFee() + model.collectionTax()), Theme.ORANGE);
        line = detailRow(extractor, left, right, line, "flipperino.detail.data",
                dataAge(opportunity) + " · "
                        + AlertFormatter.remaining(opportunity.endsAtInstant(), Instant.now()),
                Theme.MUTED);

        line += 2;
        extractor.fill(left, line, right, line + 1, Theme.withAlpha(Theme.BORDER, 120));
        line += 6;
        extractor.text(this.font, Component.translatable("flipperino.detail.comparables"),
                left, line, Theme.FAINT);
        line += 11;
        if (loading) {
            extractor.text(this.font, Component.translatable("flipperino.detail.loading"),
                    left, line, Theme.MUTED);
        } else if (explanationError != null) {
            extractor.text(this.font, Component.literal(explanationError),
                    left, line, Theme.RED);
        } else if (explanation != null) {
            line = detailRow(extractor, left, right, line, "flipperino.detail.sold",
                    Component.translatable("flipperino.detail.sold_value",
                            explanation.comparables().count(),
                            explanation.comparables().windowHours()).getString(),
                    Theme.TEXT);
        }

        line += 3;
        extractor.text(this.font, Component.translatable("flipperino.detail.warnings"),
                left, line, Theme.FAINT);
        line += 11;
        if (opportunity.riskFlags().isEmpty()) {
            extractor.text(this.font, Component.translatable("flipperino.detail.no_warnings"),
                    left, line, Theme.GREEN);
        } else {
            int pillX = left;
            int pillY = line;
            for (String flag : opportunity.riskFlags()) {
                String label = warningText(model, flag);
                int pillWidth = this.font.width(label) + 10;
                if (pillX + pillWidth > right) {
                    pillX = left;
                    pillY += 15;
                }
                Theme.pill(extractor, this.font, label, pillX, pillY,
                        Theme.ORANGE, Theme.ORANGE_DARK);
                pillX += pillWidth + 4;
            }
        }
    }

    private int detailRow(
            GuiGraphicsExtractor extractor,
            int left,
            int right,
            int y,
            String labelKey,
            String value,
            int color) {
        extractor.text(this.font, Component.translatable(labelKey), left, y, Theme.FAINT);
        extractor.text(this.font, Component.literal(truncate(value, right - left - 78)),
                left + 74, y, color);
        return y + 12;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int x = panelX();
        int width = listWidth();
        int right = x + width;
        if (event.x() < x + 1 || event.x() > right - 1) {
            return false;
        }
        int headerY = contentTop();
        if (event.y() >= headerY && event.y() < headerY + 12) {
            int openX = right - 46;
            int ageX = openX - 46;
            int confX = ageX - 44;
            int marginX = confX - 56;
            int profitX = marginX - 72;
            int priceX = profitX - 64;
            OpportunityListModel.Sort next = null;
            if (event.x() < priceX - 6) {
                next = OpportunityListModel.Sort.NAME;
            } else if (event.x() < profitX - 6) {
                next = OpportunityListModel.Sort.PRICE;
            } else if (event.x() < marginX - 4) {
                next = OpportunityListModel.Sort.PROFIT;
            } else if (event.x() < confX - 4) {
                next = OpportunityListModel.Sort.MARGIN;
            } else if (event.x() < ageX - 4) {
                next = OpportunityListModel.Sort.CONFIDENCE;
            } else if (event.x() < ageX + 44) {
                next = OpportunityListModel.Sort.AGE;
            }
            if (next != null) {
                sort = next;
                context.configs().get().sort = sort.key();
                context.configs().save();
                rebuildView();
                return true;
            }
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
        int openX = right - 46;
        if (event.x() >= openX && event.x() <= openX + 40) {
            openAuction(opportunity);
            return true;
        }
        if (split()) {
            select(opportunity);
        } else {
            context.openWhy(this, opportunity);
        }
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
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            onClose();
            return true;
        }
        if (event.isUp() || event.isDown()) {
            int index = selectedIndex();
            int next = event.isUp() ? index - 1 : index + 1;
            if (next >= 0 && next < view.size()) {
                select(view.get(next));
                if (next < scroll) {
                    scroll = next;
                } else if (next >= scroll + visibleRows()) {
                    scroll = next - visibleRows() + 1;
                }
            }
            return true;
        }
        if (event.isConfirmation() && selected() != null) {
            openAuction(selected());
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreenAndShow(null);
    }

    private void rebuildView() {
        seenVersion = context.store().version();
        var config = context.configs().get();
        view = OpportunityListModel.view(
                        context.store().all(), sort, watchlistOnly, context.watchlist().all())
                .stream()
                .filter(opportunity -> OpportunityFilter.matches(opportunity, config))
                .toList();
        int max = Math.max(0, view.size() - visibleRows());
        scroll = Math.max(0, Math.min(scroll, max));
        if (selectedId == null || view.stream().noneMatch(
                opportunity -> opportunity.auctionId().equals(selectedId))) {
            if (!view.isEmpty()) {
                select(view.getFirst());
            } else {
                selectedId = null;
                explanation = null;
                loadedId = null;
            }
        }
    }

    private void select(Opportunity opportunity) {
        if (opportunity.auctionId().equals(selectedId)) {
            return;
        }
        selectedId = opportunity.auctionId();
        explanation = null;
        explanationError = null;
        loadedId = null;
        loading = true;
        context.feed().fetchExplanation(selectedId, result -> {
            if (!selectedId.equals(opportunity.auctionId())) {
                return;
            }
            loading = false;
            if (result.isSuccess()) {
                explanation = result.value();
                loadedId = selectedId;
            } else {
                explanationError = result.error();
            }
        });
        updateActions();
    }

    private Opportunity selected() {
        if (selectedId == null) {
            return null;
        }
        for (Opportunity opportunity : view) {
            if (opportunity.auctionId().equals(selectedId)) {
                return opportunity;
            }
        }
        return null;
    }

    private int selectedIndex() {
        Opportunity selected = selected();
        return selected == null ? -1 : view.indexOf(selected);
    }

    private void updateActions() {
        Opportunity opportunity = selected();
        boolean present = opportunity != null && split();
        for (FlatButton button : List.of(viewButton, logButton, fullButton)) {
            button.active = present;
        }
        watchButton.active = present;
        watchButton.setMessage(watchLabel());
    }

    private void viewSelected() {
        Opportunity opportunity = selected();
        if (opportunity != null) {
            openAuction(opportunity);
        }
    }

    private void openAuction(Opportunity opportunity) {
        if (this.minecraft.player == null) {
            return;
        }
        clickCommandAction(this.minecraft.player,
                "/flipperino open " + opportunity.auctionId(), this);
    }

    private void toggleWatch() {
        Opportunity opportunity = selected();
        if (opportunity != null) {
            context.watchlist().toggle(opportunity.auctionId());
            updateActions();
        }
    }

    private void logSelected() {
        Opportunity opportunity = selected();
        if (opportunity != null) {
            context.journal().logPurchase(opportunity, Instant.now());
        }
    }

    private void openFull() {
        Opportunity opportunity = selected();
        if (opportunity != null) {
            context.openWhy(this, opportunity);
        }
    }

    private void applyFilter() {
        context.configs().save();
        context.feed().refreshNow();
        rebuildView();
    }

    private void cycleProfit() {
        long current = context.configs().get().minProfit;
        context.configs().get().minProfit = next(PROFIT_STEPS, current);
    }

    private void cycleConfidence() {
        var config = context.configs().get();
        config.minConfidence = switch (config.minConfidence) {
            case "low" -> "med";
            case "med" -> "high";
            default -> "low";
        };
    }

    private void cycleCap() {
        long current = context.configs().get().maxPrice;
        context.configs().get().maxPrice = next(CAP_STEPS, current);
    }

    private void cycleCategory() {
        var config = context.configs().get();
        String current = config.categories.isEmpty() ? "" : config.categories.getFirst();
        int index = 0;
        for (int i = 0; i < CATEGORY_STEPS.length; i++) {
            if (CATEGORY_STEPS[i].equals(current)) {
                index = i;
                break;
            }
        }
        String next = CATEGORY_STEPS[(index + 1) % CATEGORY_STEPS.length];
        config.categories.clear();
        if (!next.isEmpty()) {
            config.categories.add(next);
        }
    }

    private static long next(long[] values, long current) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) {
                return values[(i + 1) % values.length];
            }
        }
        return values[0];
    }

    private Component profitLabel() {
        return Component.translatable("flipperino.filter.min_profit",
                Coins.compact(context.configs().get().minProfit));
    }

    private Component confidenceLabel() {
        return Component.translatable("flipperino.filter.confidence",
                Component.translatable(confidenceKey(context.configs().get().minConfidence)));
    }

    private Component capLabel() {
        long cap = context.configs().get().maxPrice;
        return Component.translatable("flipperino.filter.cap",
                cap == 0 ? Component.translatable("flipperino.filter.none")
                        : Component.literal(Coins.compact(cap)));
    }

    private Component categoryLabel() {
        var categories = context.configs().get().categories;
        return Component.translatable("flipperino.filter.category",
                categories.isEmpty()
                        ? Component.translatable("flipperino.filter.all")
                        : Component.literal(categories.getFirst()));
    }

    private Component watchLabel() {
        Opportunity opportunity = selected();
        boolean watched = opportunity != null
                && context.watchlist().contains(opportunity.auctionId());
        return Component.translatable(watched
                ? "flipperino.action.unwatch"
                : "flipperino.action.watch");
    }

    private String confidenceKey(String confidence) {
        return switch (confidence) {
            case "high" -> "flipperino.confidence.high";
            case "low" -> "flipperino.confidence.low";
            default -> "flipperino.confidence.med";
        };
    }

    private String warningText(AlertViewModel model, String code) {
        String key = model.warningKey(code);
        return "flipperino.warning.unknown".equals(key)
                ? Component.translatable(key, code).getString()
                : Component.translatable(key).getString();
    }

    private String dataAge(Opportunity opportunity) {
        long age = AlertViewModel.dataAgeSeconds(opportunity, Instant.now());
        if (age < 0) {
            return Component.translatable("flipperino.age.unknown").getString();
        }
        if (age < 60) {
            return Component.translatable("flipperino.age.seconds", age).getString();
        }
        if (age < 3_600) {
            return Component.translatable("flipperino.age.minutes", age / 60).getString();
        }
        if (age < 86_400) {
            return Component.translatable("flipperino.age.hours", age / 3_600).getString();
        }
        return Component.translatable("flipperino.age.days", age / 86_400).getString();
    }

    private String relative(Instant instant) {
        long age = Math.max(0, Duration.between(instant, Instant.now()).getSeconds());
        if (age < 60) {
            return Component.translatable("flipperino.age.short_seconds", age).getString();
        }
        if (age < 3_600) {
            return Component.translatable("flipperino.age.short_minutes", age / 60).getString();
        }
        return Component.translatable("flipperino.age.short_hours", age / 3_600).getString();
    }

    private static String signed(long value) {
        return (value >= 0 ? "+" : "-") + Coins.compact(Math.abs(value));
    }

    private static String exact(long value) {
        return String.format(java.util.Locale.ROOT, "%,d", value);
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
