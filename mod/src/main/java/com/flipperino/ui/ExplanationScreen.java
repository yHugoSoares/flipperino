package com.flipperino.ui;

import com.flipperino.feed.Opportunity;
import com.flipperino.journal.JournalManager;
import com.flipperino.market.ExplanationProvider;
import com.flipperino.rest.ValuationExplanation;
import com.flipperino.util.Coins;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Full valuation explanation fetched from /valuations/{auction_id}. */
public final class ExplanationScreen extends Screen {
    private final Screen parent;
    private final Opportunity opportunity;
    private final ExplanationProvider explanations;
    private final WatchlistManager watchlist;
    private final JournalManager journal;
    private final Predicate<String> isActive;

    private Button watchButton;
    private Button logButton;
    private ValuationExplanation explanation;
    private String error;
    private boolean loading = true;
    private boolean fetched;

    public ExplanationScreen(
            Screen parent,
            Opportunity opportunity,
            ExplanationProvider explanations,
            WatchlistManager watchlist,
            JournalManager journal,
            Predicate<String> isActive) {
        super(Component.literal("Valuation explanation"));
        this.parent = parent;
        this.opportunity = opportunity;
        this.explanations = explanations;
        this.watchlist = watchlist;
        this.journal = journal;
        this.isActive = isActive;
    }

    @Override
    protected void init() {
        super.init();
        int y = this.height - 28;
        int gap = 8;
        int buttonWidth = Math.min(90, (this.width - 40 - gap * 4) / 5);
        int total = buttonWidth * 5 + gap * 4;
        int x = (this.width - total) / 2;

        addRenderableWidget(Button.builder(Component.literal("Back"), button -> close())
                .bounds(x, y, buttonWidth, 18)
                .build());
        watchButton = addRenderableWidget(Button.builder(watchLabel(), button -> {
                    watchlist.toggle(opportunity.auctionId());
                    button.setMessage(watchLabel());
                })
                .bounds(x + buttonWidth + gap, y, buttonWidth, 18)
                .build());
        boolean logged = journal.hasEntry(opportunity.auctionId());
        logButton = addRenderableWidget(Button.builder(
                        Component.literal(logged ? "Logged" : "Log buy"),
                        button -> {
                            if (journal.logPurchase(opportunity, Instant.now())) {
                                button.setMessage(Component.literal("Logged"));
                                button.active = false;
                            }
                        })
                .bounds(x + (buttonWidth + gap) * 2, y, buttonWidth, 18)
                .build());
        logButton.active = !logged;
        addRenderableWidget(Button.builder(Component.literal("Reload"), button -> fetch())
                .bounds(x + (buttonWidth + gap) * 3, y, buttonWidth, 18)
                .build());
        Button open = addRenderableWidget(Button.builder(Component.literal("Open"), button -> {
                    if (!isActive.test(opportunity.auctionId())) {
                        error = "Auction is no longer active";
                        return;
                    }
                    if (this.minecraft.player != null) {
                        clickCommandAction(
                                this.minecraft.player,
                                "/viewauction " + opportunity.auctionId(),
                                this);
                    }
                })
                .bounds(x + (buttonWidth + gap) * 4, y, buttonWidth, 18)
                .build());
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
        int contentWidth = Math.min(this.width - 20, 520);
        int left = (this.width - contentWidth) / 2;
        int y = 30;

        extractor.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);
        extractor.fill(left - 6, 24, left + contentWidth + 6, this.height - 34, 0x66000000);

        String name = opportunity.item().name();
        extractor.text(this.font, Component.literal(name), left, y, 0xFFFFD700);
        y += 13;
        extractor.text(this.font, Component.literal(opportunity.item().itemId()
                        + " | " + opportunity.item().category()
                        + " | " + opportunity.item().tier()),
                left, y, 0xFFAAAAAA);
        y += 18;

        if (loading) {
            extractor.text(this.font, Component.literal("Loading explanation..."), left, y, 0xFFAAAAAA);
            return;
        }
        if (error != null) {
            extractor.text(this.font, Component.literal(error).withStyle(ChatFormatting.RED),
                    left, y, 0xFFFF5555);
            return;
        }
        if (explanation == null) {
            return;
        }

        ValuationExplanation value = explanation;
        y = draw(extractor, left, y, "Buy price", Coins.compact(value.buyPrice()) + " coins", 0xFFFFFFFF);
        y = draw(extractor, left, y, "Resale range",
                Coins.compact(value.resale().low()) + " / "
                        + Coins.compact(value.resale().median()) + " / "
                        + Coins.compact(value.resale().high()) + " coins",
                0xFFFFFFFF);
        y = draw(extractor, left, y, "Fees",
                Coins.compact(value.fees().listing()) + " listing + "
                        + Coins.compact(value.fees().collection()) + " collection = "
                        + Coins.compact(value.fees().total()),
                0xFFFFFFFF);
        long netProfit = opportunity.netProfit();
        long percent = Math.round(opportunity.margin() * 100.0);
        y = draw(extractor, left, y, "Net profit (median)",
                (netProfit >= 0 ? "+" : "-") + Coins.compact(Math.abs(netProfit))
                        + " coins (" + percent + "%)",
                netProfit >= 0 ? 0xFF55FF55 : 0xFFFF5555);
        y = draw(extractor, left, y, "Comparables",
                value.comparables().count() + " in "
                        + value.comparables().windowHours() + "h"
                        + (value.comparables().recencyWeighted() ? ", recency-weighted" : ""),
                0xFFFFFFFF);
        y = draw(extractor, left, y, "Confidence", value.confidence(), confidenceColor(value.confidence()));
        y = draw(extractor, left, y, "Expected hold",
                String.format(java.util.Locale.ROOT, "%.1fh", opportunity.expectedHoldHours()),
                0xFFFFFFFF);
        y = draw(extractor, left, y, "Model",
                value.modelVersion() + " | " + value.computedAt(),
                0xFFAAAAAA);

        String warnings = value.warnings().isEmpty() ? "none" : String.join(", ", value.warnings());
        y = draw(extractor, left, y, "Warnings", warnings,
                value.warnings().isEmpty() ? 0xFF55FF55 : 0xFFFFAA00);

        y += 6;
        extractor.text(this.font, Component.literal("Reasoning"), left, y, 0xFFDDDDDD);
        y += 12;
        int bottomLimit = this.height - 40;
        for (String line : value.reasoning()) {
            List<FormattedCharSequence> wrapped = this.font.split(
                    Component.literal("- " + line),
                    contentWidth - 4);
            for (FormattedCharSequence sequence : wrapped) {
                if (y > bottomLimit) {
                    return;
                }
                extractor.text(this.font, sequence, left, y, 0xFFAAAAAA);
                y += 11;
            }
        }
    }

    @Override
    public void onClose() {
        close();
    }

    private int draw(
            GuiGraphicsExtractor extractor,
            int left,
            int y,
            String label,
            String value,
            int color) {
        extractor.text(this.font, Component.literal(label + ": "), left, y, 0xFFAAAAAA);
        extractor.text(this.font, Component.literal(value), left + 110, y, color);
        return y + 13;
    }

    private static int confidenceColor(String confidence) {
        return switch (confidence) {
            case "high" -> 0xFF55FF55;
            case "med" -> 0xFFFFAA00;
            default -> 0xFFFF5555;
        };
    }

    private void fetch() {
        loading = true;
        error = null;
        explanations.fetchExplanation(opportunity.auctionId(), result -> {
            loading = false;
            if (result.isSuccess()) {
                explanation = result.value();
            } else {
                error = "Could not load explanation: " + result.error();
            }
        });
    }

    private Component watchLabel() {
        return Component.literal(
                        watchlist.contains(opportunity.auctionId()) ? "Unwatch" : "Watch")
                .withStyle(watchlist.contains(opportunity.auctionId())
                        ? ChatFormatting.GOLD
                        : ChatFormatting.GRAY);
    }

    private void close() {
        this.minecraft.setScreenAndShow(parent);
    }
}
