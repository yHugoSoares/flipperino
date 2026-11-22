package com.flipperino.ui;

import com.flipperino.journal.JournalEntry;
import com.flipperino.util.Coins;
import java.time.Instant;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Detail and sale editor for one journal entry. */
public final class JournalEntryScreen extends Screen {
    private final Screen parent;
    private final UiContext context;
    private final JournalEntry entry;

    private EditBox salePrice;
    private String error;

    public JournalEntryScreen(Screen parent, UiContext context, JournalEntry entry) {
        super(Component.translatable("flipperino.journal.entry"));
        this.parent = parent;
        this.context = context;
        this.entry = entry;
    }

    private int panelWidth() {
        return Math.min(this.width - 24, 440);
    }

    private int panelX() {
        return (this.width - panelWidth()) / 2;
    }

    private int panelHeight() {
        return Math.min(this.height - 20, 320);
    }

    private int panelY() {
        return Math.max(10, (this.height - panelHeight()) / 2);
    }

    @Override
    protected void init() {
        super.init();
        Theme.setColorblind(context.configs().get().colorblind);
        boolean sold = entry.isSold();
        if (!sold) {
            salePrice = new EditBox(this.font, panelX() + 110, panelY() + 186, 140, 18,
                    Component.translatable("flipperino.journal.sale_price"));
            salePrice.setMaxLength(15);
            salePrice.setValue(entry.salePrice > 0 ? Long.toString(entry.salePrice) : "");
            addRenderableWidget(salePrice);
        }

        int y = panelY() + panelHeight() - 26;
        int gap = 6;
        int count = sold ? 2 : 4;
        int width = Math.min(96, (panelWidth() - 28 - gap * (count - 1)) / count);
        int x = panelX() + (panelWidth() - (width * count + gap * (count - 1))) / 2;

        addRenderableWidget(new FlatButton(x, y, width, 18,
                Component.translatable("flipperino.button.back"), this.font,
                Theme.BTN, Theme.TEXT, Theme.FAINT, this::close));
        if (!sold) {
            addRenderableWidget(new FlatButton(x + width + gap, y, width, 18,
                    Component.translatable("flipperino.journal.use_estimate"), this.font,
                    Theme.BTN, Theme.MUTED, Theme.FAINT,
                    () -> salePrice.setValue(Long.toString(entry.estimatedResale))));
            addRenderableWidget(new FlatButton(x + (width + gap) * 2, y, width, 18,
                    Component.translatable("flipperino.journal.mark_sold"), this.font,
                    Theme.BTN_GREEN, Theme.GREEN, Theme.GREEN, this::markSold));
        }
        addRenderableWidget(new FlatButton(x + (width + gap) * (count - 1), y, width, 18,
                Component.translatable("flipperino.button.delete"), this.font,
                Theme.BTN_RED, Theme.RED, Theme.RED,
                () -> {
                    context.journal().delete(entry.id);
                    close();
                }));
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
        extractor.fill(px + 1, py + 1, right - 1, py + 26, Theme.HEADER);
        extractor.fill(px + 1, py + 25, right - 1, py + 26, Theme.GOLD);
        extractor.text(this.font, Component.translatable("flipperino.journal.entry"),
                px + 10, py + 7, Theme.GOLD);

        int left = px + 14;
        int y = py + 34;
        extractor.text(this.font, Component.literal(entry.itemName), left, y, Theme.GOLD);
        y += 12;
        extractor.text(this.font, Component.literal(entry.itemId + " · " + entry.category
                        + " · " + entry.tier), left, y, Theme.FAINT);
        y += 16;

        y = row(extractor, left, y, "flipperino.journal.bought", entry.boughtAt, Theme.MUTED);
        y = row(extractor, left, y, "flipperino.journal.buy",
                Coins.compact(entry.buyPrice), Theme.TEXT);
        y = row(extractor, left, y, "flipperino.journal.est_resale",
                Coins.compact(entry.estimatedResale), Theme.BLUE);
        y = row(extractor, left, y, "flipperino.journal.est_net",
                signed(entry.estimatedNetProfit), Theme.profitColor(entry.estimatedNetProfit));
        y = row(extractor, left, y, "flipperino.journal.confidence",
                Component.translatable(confidenceKey(entry.confidence)).getString(),
                Theme.confidenceColor(entry.confidence));
        String flags = entry.riskFlags == null || entry.riskFlags.isEmpty()
                ? Component.translatable("flipperino.detail.no_warnings").getString()
                : String.join(", ", entry.riskFlags);
        y = row(extractor, left, y, "flipperino.journal.flags", flags, Theme.ORANGE);

        if (entry.isSold()) {
            y += 2;
            y = row(extractor, left, y, "flipperino.journal.sale",
                    Coins.compact(entry.salePrice), Theme.TEXT);
            y = row(extractor, left, y, "flipperino.journal.realized",
                    signed(entry.realizedProfit()), Theme.profitColor(entry.realizedProfit()));
            y = row(extractor, left, y, "flipperino.journal.error",
                    signed(entry.estimateError()), Theme.profitColor(entry.estimateError()));
            row(extractor, left, y, "flipperino.journal.hold",
                    String.format(java.util.Locale.ROOT, "%.1fh", entry.holdHours()), Theme.MUTED);
        } else {
            extractor.text(this.font, Component.translatable("flipperino.journal.sale_price"),
                    left, py + 189, Theme.FAINT);
            extractor.text(this.font, Component.translatable("flipperino.journal.sale_hint"),
                    left, py + 210, Theme.FAINT);
        }

        if (error != null) {
            extractor.centeredText(this.font, Component.literal(error),
                    px + pw / 2, py + ph - 42, Theme.RED);
        }
    }

    private int row(
            GuiGraphicsExtractor extractor,
            int x,
            int y,
            String key,
            String value,
            int color) {
        extractor.text(this.font, Component.translatable(key), x, y, Theme.FAINT);
        extractor.text(this.font, Component.literal(value), x + 92, y, color);
        return y + 12;
    }

    private void markSold() {
        if (salePrice == null) {
            return;
        }
        try {
            long price = Long.parseLong(salePrice.getValue().trim());
            if (price <= 0) {
                error = Component.translatable("flipperino.journal.error_price").getString();
                return;
            }
            if (!context.journal().markSold(entry.id, price, Instant.now())) {
                error = Component.translatable("flipperino.journal.error_update").getString();
                return;
            }
            close();
        } catch (NumberFormatException exception) {
            error = Component.translatable("flipperino.journal.error_number").getString();
        }
    }

    private static String confidenceKey(String confidence) {
        return switch (confidence) {
            case "high" -> "flipperino.confidence.high";
            case "low" -> "flipperino.confidence.low";
            default -> "flipperino.confidence.med";
        };
    }

    private void close() {
        this.minecraft.setScreenAndShow(parent);
    }

    private static String signed(long value) {
        return (value >= 0 ? "+" : "-") + Coins.compact(Math.abs(value));
    }
}
