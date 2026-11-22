package com.flipperino.ui;

import com.flipperino.journal.JournalEntry;
import com.flipperino.journal.JournalStats;
import com.flipperino.journal.JournalSummary;
import com.flipperino.util.Coins;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Journal tab: totals, per-category summary, manual entries and CSV export. */
public final class JournalScreen extends Screen {
    private static final int ROW_HEIGHT = 20;
    private static final int HEADER_HEIGHT = 26;

    private enum Filter {
        ALL,
        OPEN,
        SOLD
    }

    private final UiContext context;
    private List<JournalEntry> view = List.of();
    private Filter filter = Filter.ALL;
    private int scroll;
    private long seenVersion = -1;
    private String notice;

    private FlatButton filterButton;

    public JournalScreen(UiContext context) {
        super(Component.translatable("flipperino.screen.journal"));
        this.context = context;
    }

    private int panelX() {
        return 12;
    }

    private int panelY() {
        return Tabs.contentTop() + 2;
    }

    private int panelWidth() {
        return this.width - 24;
    }

    private int panelHeight() {
        return this.height - panelY() - 8;
    }

    private int panelRight() {
        return panelX() + panelWidth();
    }

    private int rowsTop() {
        return panelY() + HEADER_HEIGHT + 70;
    }

    private int footerY() {
        return panelY() + panelHeight() - 24;
    }

    private int visibleRows() {
        return Math.max(1, (footerY() - 4 - rowsTop()) / ROW_HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        Tabs.add(this, this.font, context, Tabs.Tab.JOURNAL,
                widget -> this.addRenderableWidget(widget));
        Theme.setColorblind(context.configs().get().colorblind);

        filterButton = addRenderableWidget(new FlatButton(
                panelX() + 10, footerY(), 96, 18, filterLabel(),
                this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE,
                () -> {
                    filter = switch (filter) {
                        case ALL -> Filter.OPEN;
                        case OPEN -> Filter.SOLD;
                        case SOLD -> Filter.ALL;
                    };
                    filterButton.setMessage(filterLabel());
                    rebuildView();
                }));
        addRenderableWidget(new FlatButton(
                panelX() + 112, footerY(), 110, 18,
                Component.translatable("flipperino.journal.export"),
                this.font, Theme.BTN_GREEN, Theme.GREEN, Theme.GREEN, this::export));
        rebuildView();
    }

    @Override
    public void tick() {
        super.tick();
        if (context.journal().version() != seenVersion) {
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
        extractor.text(this.font, Component.translatable("flipperino.screen.journal"),
                x + 10, y + 7, Theme.GOLD);

        JournalStats.Stats stats = JournalStats.compute(context.journal().all());
        extractor.text(this.font,
                Component.translatable("flipperino.journal.open_line",
                        stats.openCount(), Coins.compact(stats.openInvested()),
                        signed(stats.openEstimatedProfit())),
                x + 10, y + 32, Theme.MUTED);
        extractor.text(this.font,
                Component.translatable("flipperino.journal.sold_line",
                        stats.soldCount(), signed(stats.realizedProfit()),
                        Math.round(stats.roi() * 100),
                        Math.round(stats.winRate() * 100),
                        String.format(java.util.Locale.ROOT, "%.1f", stats.averageHoldHours()),
                        Coins.compact(Math.round(stats.meanAbsoluteEstimateError()))),
                x + 10, y + 44, Theme.MUTED);

        drawCategories(extractor, x + 10, y + 58, right - 10);
        drawTable(extractor, mouseX, mouseY);
        drawFooter(extractor);
        if (notice != null) {
            extractor.text(this.font, Component.literal(notice), x + 236, footerY() + 5,
                    Theme.FAINT);
        }
    }

    private void drawCategories(GuiGraphicsExtractor extractor, int x, int y, int right) {
        List<JournalSummary.Category> categories =
                JournalSummary.byCategory(context.journal().all());
        int cursor = x;
        int shown = 0;
        for (JournalSummary.Category category : categories) {
            if (shown >= 5) {
                break;
            }
            String label = category.category() + " " + signed(category.realized());
            int width = this.font.width(label) + 10;
            if (cursor + width > right) {
                break;
            }
            Theme.pill(extractor, this.font, label, cursor, y,
                    category.realized() >= 0 ? Theme.GREEN : Theme.RED,
                    Theme.PANEL_ALT);
            cursor += width + 4;
            shown++;
        }
    }

    private void drawTable(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        int x = panelX();
        int right = panelRight();
        int top = rowsTop();
        int holdX = right - 44;
        int errorX = holdX - 66;
        int realizedX = errorX - 78;
        int soldX = realizedX - 74;
        int estX = soldX - 74;
        int buyX = estX - 70;
        int statusX = buyX - 52;
        int nameX = x + 10;
        int nameWidth = statusX - nameX - 6;

        extractor.fill(x + 1, top - 12, right - 1, top, Theme.withAlpha(Theme.BORDER, 70));
        header(extractor, "flipperino.column.item", nameX, top - 10);
        header(extractor, "flipperino.column.state", statusX, top - 10);
        header(extractor, "flipperino.column.buy", buyX, top - 10);
        header(extractor, "flipperino.column.est", estX, top - 10);
        header(extractor, "flipperino.column.sold", soldX, top - 10);
        header(extractor, "flipperino.column.realized", realizedX, top - 10);
        header(extractor, "flipperino.column.error", errorX, top - 10);
        header(extractor, "flipperino.column.hold", holdX, top - 10);

        if (view.isEmpty()) {
            extractor.centeredText(this.font, Component.translatable("flipperino.journal.empty"),
                    x + panelWidth() / 2, top + 20, Theme.MUTED);
            return;
        }

        for (int slot = 0; slot < visibleRows(); slot++) {
            int index = scroll + slot;
            if (index >= view.size()) {
                break;
            }
            JournalEntry entry = view.get(index);
            int rowY = top + slot * ROW_HEIGHT;
            boolean hovered = mouseX >= x + 1 && mouseX <= right - 1
                    && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
            int base = slot % 2 == 0 ? Theme.ROW_A : Theme.ROW_B;
            extractor.fill(x + 1, rowY, right - 1, rowY + ROW_HEIGHT - 1,
                    hovered ? Theme.lighten(base, 0.08f) : base);

            long realized = entry.isSold() ? entry.realizedProfit() : 0;
            long error = entry.isSold() ? entry.estimateError() : 0;
            extractor.text(this.font, Component.literal(truncate(entry.itemName, nameWidth)),
                    nameX, rowY + 5, Theme.TEXT);
            extractor.text(this.font, Component.translatable(entry.isSold()
                            ? "flipperino.journal.sold"
                            : "flipperino.journal.open"),
                    statusX, rowY + 5, entry.isSold() ? Theme.GREEN : Theme.ORANGE);
            extractor.text(this.font, Component.literal(Coins.compact(entry.buyPrice)),
                    buyX, rowY + 5, Theme.MUTED);
            extractor.text(this.font, Component.literal(signed(entry.estimatedNetProfit)),
                    estX, rowY + 5, Theme.MUTED);
            extractor.text(this.font, Component.literal(entry.isSold()
                            ? Coins.compact(entry.salePrice) : "-"),
                    soldX, rowY + 5, Theme.MUTED);
            extractor.text(this.font, Component.literal(entry.isSold()
                            ? signed(realized) : "-"),
                    realizedX, rowY + 5, Theme.profitColor(realized));
            extractor.text(this.font, Component.literal(entry.isSold()
                            ? signed(error) : "-"),
                    errorX, rowY + 5, Theme.profitColor(error));
            extractor.text(this.font, Component.literal(entry.isSold()
                            ? String.format(java.util.Locale.ROOT, "%.1fh", entry.holdHours())
                            : "-"),
                    holdX, rowY + 5, Theme.MUTED);
        }
    }

    private void header(GuiGraphicsExtractor extractor, String key, int x, int y) {
        extractor.text(this.font, Component.translatable(key), x, y, Theme.FAINT);
    }

    private void drawFooter(GuiGraphicsExtractor extractor) {
        extractor.fill(panelX() + 1, footerY() - 3, panelRight() - 1, footerY() - 2,
                Theme.withAlpha(Theme.BORDER, 110));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int x = panelX();
        int right = panelRight();
        if (event.x() < x || event.x() > right || event.y() < rowsTop()) {
            return false;
        }
        int row = (int) ((event.y() - rowsTop()) / ROW_HEIGHT);
        int index = scroll + row;
        if (index < 0 || index >= view.size()) {
            return false;
        }
        context.openJournalEntry(this, view.get(index));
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
        this.minecraft.setScreenAndShow(null);
    }

    private void rebuildView() {
        seenVersion = context.journal().version();
        List<JournalEntry> items = new ArrayList<>();
        for (JournalEntry entry : context.journal().all()) {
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

    private void export() {
        Path path = context.journal().path().resolveSibling("flipperino-journal.csv");
        try {
            Files.writeString(path, JournalSummary.toCsv(context.journal().all()),
                    StandardCharsets.UTF_8);
            notice = Component.translatable("flipperino.journal.exported",
                    path.getFileName().toString()).getString();
        } catch (IOException exception) {
            notice = Component.translatable("flipperino.journal.export_failed").getString();
        }
    }

    private Component filterLabel() {
        return Component.translatable("flipperino.journal.filter",
                Component.translatable("flipperino.journal.filter."
                        + filter.name().toLowerCase()));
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
