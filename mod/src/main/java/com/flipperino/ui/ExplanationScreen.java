package com.flipperino.ui;

import com.flipperino.feed.Opportunity;
import com.flipperino.rest.ValuationExplanation;
import com.flipperino.util.AuctionIds;
import com.flipperino.util.Coins;
import java.time.Instant;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Deal detail: big numbers first, then the reasoning and one-click actions. */
public final class ExplanationScreen extends Screen {
    private static final int MAX_PANEL = 560;

    private final Screen parent;
    private final UiContext context;
    private final Opportunity opportunity;

    private FlatButton watchButton;
    private FlatButton logButton;
    private ValuationExplanation explanation;
    private String error;
    private boolean loading = true;
    private boolean fetched;

    public ExplanationScreen(Screen parent, UiContext context, Opportunity opportunity) {
        super(Component.translatable("flipperino.detail.full"));
        this.parent = parent;
        this.context = context;
        this.opportunity = opportunity;
    }

    private int panelWidth() {
        return Math.min(this.width - 24, MAX_PANEL);
    }

    private int panelX() {
        return (this.width - panelWidth()) / 2;
    }

    private int panelY() {
        return Math.max(10, (this.height - panelHeight()) / 2);
    }

    private int panelHeight() {
        return Math.min(this.height - 20, 470);
    }

    @Override
    protected void init() {
        super.init();
        Theme.setColorblind(context.configs().get().colorblind);
        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int y = py + panelHeight() - 26;
        int gap = 6;
        int width = (pw - 24 - gap * 4) / 5;
        int x = px + 12;

        addRenderableWidget(new FlatButton(x, y, width, 18, Component.translatable("flipperino.button.back"),
                this.font, Theme.BTN, Theme.TEXT, Theme.FAINT, this::close));

        watchButton = addRenderableWidget(new FlatButton(
                x + (width + gap), y, width, 18, watchLabel(),
                this.font, Theme.BTN_GOLD, Theme.GOLD, Theme.GOLD,
                () -> {
                    context.watchlist().toggle(opportunity.auctionId());
                    watchButton.setMessage(watchLabel());
                }));

        boolean logged = context.journal().hasEntry(opportunity.auctionId());
        logButton = addRenderableWidget(new FlatButton(
                x + (width + gap) * 2, y, width, 18,
                Component.literal(logged ? "Logged" : "Log buy"),
                this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE,
                () -> {
                    if (context.journal().logPurchase(opportunity, Instant.now())) {
                        logButton.setMessage(Component.translatable("flipperino.action.logged"));
                        logButton.active = false;
                    }
                }));
        logButton.active = !logged;

        addRenderableWidget(new FlatButton(
                x + (width + gap) * 3, y, width, 18, Component.translatable("flipperino.action.reload"),
                this.font, Theme.BTN, Theme.MUTED, Theme.FAINT, this::fetch));

        FlatButton open = addRenderableWidget(new FlatButton(
                x + (width + gap) * 4, y, width, 18, Component.translatable("flipperino.action.view"),
                this.font, Theme.BTN_GREEN, Theme.GREEN, Theme.GREEN,
                () -> {
                    if (!AuctionIds.isValid(opportunity.auctionId())) {
                        error = "Invalid auction id";
                        return;
                    }
                    if (!context.feed().isActive(opportunity.auctionId())) {
                        error = Component.translatable("flipperino.detail.error_inactive").getString();
                        return;
                    }
                    if (this.minecraft.player != null) {
                        clickCommandAction(
                                this.minecraft.player,
                                "/viewauction " + opportunity.auctionId(),
                                this);
                    }
                }));
        open.active = this.minecraft.player != null;

        if (!fetched) {
            fetched = true;
            fetch();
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

        extractor.fill(px + 1, py + 1, right - 1, py + 40, Theme.HEADER);
        extractor.fill(px + 1, py + 39, right - 1, py + 40, Theme.BORDER);
        extractor.text(this.font, Component.literal(truncate(opportunity.item().name(), pw - 130)),
                px + 14, py + 8, Theme.GOLD);
        extractor.text(this.font,
                Component.literal(opportunity.item().itemId() + "  |  "
                        + opportunity.item().tier() + "  |  " + opportunity.item().category()),
                px + 14, py + 21, Theme.FAINT);

        String confidence = opportunity.confidence();
        int confColor = Theme.confidenceColor(confidence);
        int confWidth = this.font.width(confidence) + 14;
        Theme.pill(extractor, this.font, confidence.toUpperCase(),
                right - 14 - confWidth, py + 14, confColor,
                Theme.confidenceBackground(confidence));

        drawNumbers(extractor, px, py, pw, right);
        drawBody(extractor, px, py, pw, right);
    }

    private void drawNumbers(GuiGraphicsExtractor extractor, int px, int py, int pw, int right) {
        int y = py + 50;
        int gap = 6;
        int cardWidth = (pw - 28 - gap * 2) / 3;
        int x = px + 14;

        card(extractor, x, y, cardWidth, Component.translatable("flipperino.column.buy"), Coins.compact(opportunity.buyPrice()), Theme.TEXT);
        card(extractor, x + cardWidth + gap, y, cardWidth, Component.translatable("flipperino.column.resale"),
                Coins.compact(opportunity.resale().median()), Theme.BLUE);
        card(extractor, x + (cardWidth + gap) * 2, y, cardWidth, Component.translatable("flipperino.column.profit"),
                (opportunity.netProfit() >= 0 ? "+" : "-")
                        + Coins.compact(Math.abs(opportunity.netProfit())),
                Theme.profitColor(opportunity.netProfit()));
        extractor.fill(px + 14, y + 34, right - 14, y + 35, Theme.withAlpha(Theme.BORDER, 120));
    }

    private void card(GuiGraphicsExtractor extractor, int x, int y, int width,
                      Component label, String value, int color) {
        extractor.fill(x, y, x + width, y + 30, Theme.PANEL_ALT);
        Theme.border(extractor, x, y, width, 30, Theme.BORDER);
        extractor.text(this.font, label, x + 6, y + 5, Theme.FAINT);
        extractor.text(this.font, Component.literal(value), x + 6, y + 16, color);
    }

    private void drawBody(GuiGraphicsExtractor extractor, int px, int py, int pw, int right) {
        int contentX = px + 14;
        int contentWidth = pw - 28;
        int y = py + 92;

        if (loading) {
            extractor.text(this.font, Component.translatable("flipperino.detail.loading_reasoning"),
                    contentX, y, Theme.MUTED);
            return;
        }
        if (error != null) {
            extractor.fill(contentX, y - 3, right - 14, y + 14, Theme.RED_DARK);
            Theme.border(extractor, contentX, y - 3, contentWidth, 17,
                    Theme.withAlpha(Theme.RED, 120));
            extractor.text(this.font, Component.literal(error), contentX + 6, y + 2, Theme.RED);
            return;
        }
        if (explanation == null) {
            return;
        }

        ValuationExplanation value = explanation;
        long fees = value.fees().listing() + value.fees().collection();
        y = row(extractor, contentX, y, contentWidth,
                Component.translatable("flipperino.detail.resale").getString(),
                Coins.compact(value.resale().low()) + "  /  "
                        + Coins.compact(value.resale().median()) + "  /  "
                        + Coins.compact(value.resale().high()),
                Theme.TEXT);
        y = row(extractor, contentX, y, contentWidth,
                Component.translatable("flipperino.detail.fees").getString(),
                Component.translatable("flipperino.detail.fees_value",
                        Coins.compact(value.fees().listing()),
                        Coins.compact(value.fees().collection()),
                        Coins.compact(fees)).getString(),
                Theme.ORANGE);
        y = row(extractor, contentX, y, contentWidth,
                Component.translatable("flipperino.detail.comparables_label").getString(),
                Component.translatable("flipperino.detail.comparables_value",
                        value.comparables().count(),
                        value.comparables().windowHours(),
                        value.comparables().recencyWeighted()
                                ? Component.translatable("flipperino.detail.weighted").getString()
                                : "").getString(),
                Theme.TEXT);
        y = row(extractor, contentX, y, contentWidth,
                Component.translatable("flipperino.detail.hold").getString(),
                String.format(java.util.Locale.ROOT, "%.0fh", opportunity.expectedHoldHours()),
                Theme.TEXT);

        y += 2;
        extractor.fill(contentX, y, right - 14, y + 1, Theme.withAlpha(Theme.BORDER, 120));
        y += 8;
        extractor.text(this.font, Component.literal(Component.translatable("flipperino.detail.why").getString()), contentX, y, Theme.GOLD);
        y += 13;

        int bottom = py + panelHeight() - 34;
        int bulletWidth = contentWidth - 10;
        for (String line : value.reasoning()) {
            List<FormattedCharSequence> wrapped = this.font.split(
                    Component.literal(line), bulletWidth);
            boolean first = true;
            for (FormattedCharSequence sequence : wrapped) {
                if (y > bottom) {
                    return;
                }
                if (first) {
                    extractor.fill(contentX, y + 3, contentX + 3, y + 6, Theme.GREEN);
                }
                extractor.text(this.font, sequence, contentX + 9, y, Theme.MUTED);
                y += 11;
                first = false;
            }
        }

        y += 4;
        if (y < bottom - 44) {
            extractor.fill(contentX, y, right - 14, y + 1, Theme.withAlpha(Theme.BORDER, 120));
            y += 8;
            extractor.text(this.font, Component.literal(Component.translatable("flipperino.detail.plan").getString()), contentX, y, Theme.GOLD);
            y += 13;
            extractor.text(this.font,
                    Component.translatable("flipperino.detail.plan_buy",
                            Coins.compact(opportunity.buyPrice()),
                            Coins.compact(opportunity.resale().median()),
                            Math.round(opportunity.margin() * 100) + "%"),
                    contentX, y, Theme.TEXT);
            y += 12;
            extractor.text(this.font,
                    Component.translatable("flipperino.detail.plan_hold",
                            String.format(java.util.Locale.ROOT, "%.0fh",
                                    opportunity.expectedHoldHours())),
                    contentX, y, Theme.MUTED);
            y += 12;
        }

        if (!value.warnings().isEmpty()) {
            y += 3;
            int x = contentX;
            for (String warning : value.warnings()) {
                int width = this.font.width(warning) + 10;
                if (x + width > right - 14) {
                    x = contentX;
                    y += 14;
                }
                if (y > bottom) {
                    return;
                }
                Theme.pill(extractor, this.font, warning, x, y,
                        Theme.ORANGE, Theme.ORANGE_DARK);
                x += width + 4;
            }
        }
    }

    private int row(GuiGraphicsExtractor extractor, int x, int y, int width,
                    String label, String value, int color) {
        extractor.text(this.font, Component.literal(label), x, y, Theme.FAINT);
        extractor.text(this.font, Component.literal(truncate(value, width - 104)),
                x + 104, y, color);
        return y + 13;
    }

    @Override
    public void onClose() {
        close();
    }

    private void close() {
        this.minecraft.setScreenAndShow(parent);
    }

    private Component watchLabel() {
        return Component.literal(context.watchlist().contains(opportunity.auctionId())
                ? "Unwatch" : "Watch");
    }

    private void fetch() {
        loading = true;
        error = null;
        context.feed().fetchExplanation(opportunity.auctionId(), result -> {
            loading = false;
            if (result.isSuccess()) {
                explanation = result.value();
            } else {
                error = Component.translatable("flipperino.detail.error_load", result.error()).getString();
            }
        });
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
