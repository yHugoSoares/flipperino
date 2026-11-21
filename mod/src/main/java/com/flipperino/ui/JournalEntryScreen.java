package com.flipperino.ui;

import com.flipperino.journal.JournalEntry;
import com.flipperino.journal.JournalManager;
import com.flipperino.util.Coins;
import java.time.Instant;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Detail/editor for one journal entry. */
public final class JournalEntryScreen extends Screen {
    private final Screen parent;
    private final JournalManager journal;
    private final JournalEntry entry;

    private EditBox salePrice;
    private String error;

    public JournalEntryScreen(Screen parent, JournalManager journal, JournalEntry entry) {
        super(Component.literal("Journal entry"));
        this.parent = parent;
        this.journal = journal;
        this.entry = entry;
    }

    @Override
    protected void init() {
        super.init();
        int contentWidth = Math.min(this.width - 20, 360);
        int left = (this.width - contentWidth) / 2;
        boolean sold = entry.isSold();
        if (!sold) {
            salePrice = new EditBox(this.font, left, 156, 180, 18, Component.literal("Sale price"));
            salePrice.setMaxLength(15);
            salePrice.setValue(entry.salePrice > 0 ? Long.toString(entry.salePrice) : "");
            addRenderableWidget(salePrice);
        }

        int y = this.height - 28;
        int gap = 8;
        int buttons = sold ? 2 : 4;
        int width = Math.min(90, (this.width - 40 - gap * (buttons - 1)) / buttons);
        int total = width * buttons + gap * (buttons - 1);
        int x = (this.width - total) / 2;

        addRenderableWidget(Button.builder(Component.literal("Back"), button -> close())
                .bounds(x, y, width, 18)
                .build());
        if (!sold) {
            addRenderableWidget(Button.builder(Component.literal("Use est"), button ->
                            salePrice.setValue(Long.toString(entry.estimatedResale)))
                    .bounds(x + width + gap, y, width, 18)
                    .build());
            addRenderableWidget(Button.builder(Component.literal("Mark sold"), button -> markSold())
                    .bounds(x + (width + gap) * 2, y, width, 18)
                    .build());
        }
        addRenderableWidget(Button.builder(Component.literal("Delete").withStyle(ChatFormatting.RED),
                        button -> {
                            journal.delete(entry.id);
                            close();
                        })
                .bounds(x + (width + gap) * (buttons - 1), y, width, 18)
                .build());
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            float delta) {
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        int contentWidth = Math.min(this.width - 20, 360);
        int left = (this.width - contentWidth) / 2;
        int labelColor = 0xFFAAAAAA;

        extractor.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);
        extractor.fill(left - 8, 26, left + contentWidth + 8, this.height - 34, 0x66000000);

        extractor.text(this.font, Component.literal(entry.itemName), left, 34, 0xFFFFD700);
        extractor.text(this.font, Component.literal(entry.itemId + " | " + entry.category
                        + " | " + entry.tier),
                left, 47, labelColor);

        extractor.text(this.font, Component.literal("Bought: " + entry.boughtAt), left, 66, labelColor);
        extractor.text(this.font, Component.literal("Buy price: " + Coins.compact(entry.buyPrice)
                        + " coins"),
                left, 79, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("Estimated resale: "
                        + Coins.compact(entry.estimatedResale) + " coins"),
                left, 92, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("Estimated net: "
                        + signed(entry.estimatedNetProfit) + " coins"),
                left, 105, entry.estimatedNetProfit >= 0 ? 0xFF55FF55 : 0xFFFF5555);
        extractor.text(this.font, Component.literal("Confidence: " + entry.confidence),
                left, 118, 0xFFFFFFFF);
        String flags = entry.riskFlags == null || entry.riskFlags.isEmpty()
                ? "none"
                : String.join(", ", entry.riskFlags);
        extractor.text(this.font, Component.literal("Risk flags: " + flags),
                left, 131, 0xFFFFAA00);

        if (entry.isSold()) {
            extractor.text(this.font, Component.literal("Sale price: " + Coins.compact(entry.salePrice)
                            + " coins"),
                    left, 146, 0xFFFFFFFF);
            extractor.text(this.font, Component.literal("Realized net: "
                            + Coins.compact(entry.realizedRevenue()) + " coins"),
                    left, 159, 0xFFFFFFFF);
            extractor.text(this.font, Component.literal("Realized profit: "
                            + signed(entry.realizedProfit()) + " coins"),
                    left, 172, entry.realizedProfit() >= 0 ? 0xFF55FF55 : 0xFFFF5555);
            extractor.text(this.font, Component.literal("Estimate error: "
                            + signed(entry.estimateError()) + " coins"),
                    left, 185, entry.estimateError() >= 0 ? 0xFF55FF55 : 0xFFFF5555);
            extractor.text(this.font, Component.literal(
                            String.format(java.util.Locale.ROOT, "Hold: %.1fh", entry.holdHours())),
                    left, 198, 0xFFDDDDDD);
        } else {
            extractor.text(this.font, Component.literal("Sale price"), left, 143, labelColor);
            extractor.text(this.font, Component.literal(
                            "Enter the gross sale price; fees are applied for realized profit."),
                    left, 180, 0xFF888888);
        }

        if (error != null) {
            extractor.centeredText(this.font, Component.literal(error).withStyle(ChatFormatting.RED),
                    this.width / 2, this.height - 40, 0xFFFF5555);
        }
    }

    @Override
    public void onClose() {
        close();
    }

    private void markSold() {
        if (salePrice == null) {
            return;
        }
        try {
            long price = Long.parseLong(salePrice.getValue().trim());
            if (price <= 0) {
                error = "Sale price must be positive";
                return;
            }
            if (!journal.markSold(entry.id, price, Instant.now())) {
                error = "Could not update the entry";
                return;
            }
            close();
        } catch (NumberFormatException exception) {
            error = "Enter a valid sale price";
        }
    }

    private void close() {
        this.minecraft.setScreenAndShow(parent);
    }

    private static String signed(long value) {
        return (value >= 0 ? "+" : "-") + Coins.compact(Math.abs(value));
    }
}
