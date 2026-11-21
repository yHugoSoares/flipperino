package com.flipperino.ui;

import com.flipperino.journal.JournalEntry;
import com.flipperino.journal.JournalManager;
import com.flipperino.journal.JournalStats;
import com.flipperino.util.Coins;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Journal list with realized-profit statistics. Open from the menu or /flipperino journal. */
public final class JournalScreen extends Screen {
    private static final int ROW_HEIGHT = 20;
    private static final int ROW_TOP = 108;

    private enum Filter {
        ALL,
        OPEN,
        SOLD
    }

    private final Screen parent;
    private final JournalManager journal;

    private List<JournalEntry> view = List.of();
    private Filter filter = Filter.ALL;
    private int scroll;
    private long seenVersion = -1;

    public JournalScreen(Screen parent, JournalManager journal) {
        super(Component.literal("Flipperino journal"));
        this.parent = parent;
        this.journal = journal;
    }

    @Override
    protected void init() {
        super.init();
        int contentWidth = Math.min(this.width - 20, 640);
        int left = (this.width - contentWidth) / 2;
        addRenderableWidget(new FlatButton(
                left, 44, 130, 18, filterLabel(),
                this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE, () -> {
                    filter = switch (filter) {
                        case ALL -> Filter.OPEN;
                        case OPEN -> Filter.SOLD;
                        case SOLD -> Filter.ALL;
                    };
                    rebuildWidgets();
                    rebuildView();
                }));
        addRenderableWidget(new FlatButton(
                left + contentWidth - 70, 44, 70, 18, Component.literal("Close"),
                this.font, Theme.BTN_RED, Theme.RED, Theme.RED, this::close));
        rebuildView();
    }

    @Override
    public void tick() {
        super.tick();
        if (journal.version() != seenVersion) {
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
        int contentWidth = Math.min(this.width - 20, 640);
        int left = (this.width - contentWidth) / 2;
        int right = left + contentWidth;
        int labelColor = Theme.FAINT;
        JournalStats.Stats stats = JournalStats.compute(journal.all());

        Theme.dim(extractor, this.width, this.height);
        Theme.panel(extractor, left - 8, 4, contentWidth + 16, this.height - 8);
        extractor.fill(left - 7, 5, right + 7, 30, Theme.HEADER);
        extractor.fill(left - 7, 29, right + 7, 30, Theme.GOLD);
        extractor.text(this.font, Component.literal("JOURNAL"), left, 10, Theme.GOLD);
        extractor.text(this.font, Component.literal("realized results and estimate error"),
                left + 62, 10, Theme.FAINT);
        extractor.text(this.font, Component.literal(
                        "Open " + stats.openCount()
                                + " | invested " + Coins.compact(stats.openInvested())
                                + " | estimated " + signed(stats.openEstimatedProfit())),
                left, 70, Theme.MUTED);
        extractor.text(this.font, Component.literal(
                        "Sold " + stats.soldCount()
                                + " | realized " + signed(stats.realizedProfit())
                                + " | ROI " + Math.round(stats.roi() * 100) + "%"
                                + " | win " + Math.round(stats.winRate() * 100) + "%"
                                + " | hold " + String.format(java.util.Locale.ROOT, "%.1fh", stats.averageHoldHours())
                                + " | MAE " + Coins.compact(Math.round(stats.meanAbsoluteEstimateError()))),
                left, 84, Theme.MUTED);

        boolean compact = contentWidth < 560;
        int holdX = right - 44;
        int errorX = compact ? -1 : holdX - 70;
        int realizedX = compact ? -1 : errorX - 80;
        int soldX = compact ? -1 : realizedX - 76;
        int estX = compact ? -1 : soldX - 76;
        int buyX = estX < 0 ? right - 150 : estX - 72;
        int statusX = buyX - 48;
        int nameX = left + 4;
        int nameWidth = statusX - nameX - 4;

        extractor.text(this.font, Component.literal("ITEM"), nameX, 98, labelColor);
        extractor.text(this.font, Component.literal("STATE"), statusX, 98, labelColor);
        extractor.text(this.font, Component.literal("BUY"), buyX, 98, labelColor);
        if (!compact) {
            extractor.text(this.font, Component.literal("EST"), estX, 98, labelColor);
            extractor.text(this.font, Component.literal("SOLD"), soldX, 98, labelColor);
            extractor.text(this.font, Component.literal("REALIZED"), realizedX, 98, labelColor);
            extractor.text(this.font, Component.literal("ERROR"), errorX, 98, labelColor);
        }
        extractor.text(this.font, Component.literal("HOLD"), holdX, 98, labelColor);

        int rowCount = Math.max(1, (this.height - ROW_TOP - 24) / ROW_HEIGHT);
        if (view.isEmpty()) {
            extractor.centeredText(
                    this.font,
                    Component.literal("No journal entries. Log a purchase from an explanation panel."),
                    this.width / 2,
                    ROW_TOP + 30,
                    Theme.MUTED);
        }

        for (int slot = 0; slot < rowCount; slot++) {
            int index = scroll + slot;
            if (index >= view.size()) {
                break;
            }
            JournalEntry entry = view.get(index);
            int y = ROW_TOP + slot * ROW_HEIGHT;
            boolean hovered = mouseX >= left && mouseX <= right && mouseY >= y && mouseY < y + ROW_HEIGHT;
            int base = index % 2 == 0 ? Theme.ROW_A : Theme.ROW_B;
            extractor.fill(left, y, right, y + ROW_HEIGHT - 1,
                    hovered ? Theme.lighten(base, 0.09f) : base);

            long realized = entry.isSold() ? entry.realizedProfit() : 0;
            long error = entry.isSold() ? entry.estimateError() : 0;
            extractor.text(this.font, Component.literal(truncate(entry.itemName, nameWidth)),
                    nameX, y + 5, Theme.TEXT);
            extractor.text(this.font, Component.literal(entry.isSold() ? "SOLD" : "OPEN"),
                    statusX, y + 5, entry.isSold() ? Theme.GREEN : Theme.ORANGE);
            extractor.text(this.font, Component.literal(Coins.compact(entry.buyPrice)),
                    buyX, y + 5, Theme.MUTED);
            if (!compact) {
                extractor.text(this.font, Component.literal(signed(entry.estimatedNetProfit)),
                        estX, y + 5, Theme.MUTED);
                extractor.text(this.font, Component.literal(entry.isSold()
                                ? Coins.compact(entry.salePrice) : "-"),
                        soldX, y + 5, Theme.MUTED);
                extractor.text(this.font, Component.literal(entry.isSold() ? signed(realized) : "-"),
                        realizedX, y + 5, Theme.profitColor(realized));
                extractor.text(this.font, Component.literal(entry.isSold() ? signed(error) : "-"),
                        errorX, y + 5, Theme.profitColor(error));
            }
            extractor.text(this.font, Component.literal(entry.isSold()
                            ? String.format(java.util.Locale.ROOT, "%.1fh", entry.holdHours()) : "-"),
                    holdX, y + 5, Theme.MUTED);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int contentWidth = Math.min(this.width - 20, 640);
        int left = (this.width - contentWidth) / 2;
        int right = left + contentWidth;
        if (event.x() < left || event.x() > right || event.y() < ROW_TOP) {
            return false;
        }
        int row = (int) ((event.y() - ROW_TOP) / ROW_HEIGHT);
        int index = scroll + row;
        if (index < 0 || index >= view.size()) {
            return false;
        }
        this.minecraft.setScreenAndShow(new JournalEntryScreen(this, journal, view.get(index)));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int max = Math.max(0, view.size() - visibleRows());
        if (max == 0) {
            return false;
        }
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
        return Math.max(1, (this.height - ROW_TOP - 24) / ROW_HEIGHT);
    }

    private void rebuildView() {
        seenVersion = journal.version();
        List<JournalEntry> items = new ArrayList<>();
        for (JournalEntry entry : journal.all()) {
            if (filter == Filter.OPEN && entry.isSold()) {
                continue;
            }
            if (filter == Filter.SOLD && !entry.isSold()) {
                continue;
            }
            items.add(entry);
        }
        items.sort(Comparator.comparing(
                JournalEntry::boughtInstant,
                Comparator.nullsLast(Comparator.reverseOrder())));
        view = List.copyOf(items);
        int max = Math.max(0, view.size() - visibleRows());
        scroll = Math.max(0, Math.min(scroll, max));
    }

    private Component filterLabel() {
        return Component.literal("Filter: " + switch (filter) {
            case ALL -> "All";
            case OPEN -> "Open";
            case SOLD -> "Sold";
        });
    }

    private static String signed(long value) {
        return (value >= 0 ? "+" : "-") + Coins.compact(Math.abs(value));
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
