package com.flipperino.ui;

import com.flipperino.feed.FeedStatus;
import java.time.Duration;
import java.time.Instant;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Status tab: scanner health, data freshness, counts, and HUD frame cost. */
public final class StatusScreen extends Screen {
    private final UiContext context;

    public StatusScreen(UiContext context) {
        super(Component.translatable("flipperino.screen.status"));
        this.context = context;
    }

    private int panelWidth() {
        return Math.min(this.width - 24, 680);
    }

    private int panelX() {
        return (this.width - panelWidth()) / 2;
    }

    private int panelY() {
        return Tabs.contentTop() + 2;
    }

    private int panelHeight() {
        return Math.min(this.height - panelY() - 8, 400);
    }

    @Override
    protected void init() {
        super.init();
        Tabs.add(this, this.font, context, Tabs.Tab.STATUS,
                widget -> this.addRenderableWidget(widget));
        Theme.setColorblind(context.configs().get().colorblind);

        addRenderableWidget(new FlatButton(
                panelX() + 14, panelY() + panelHeight() - 26, 110, 18,
                Component.translatable("flipperino.status.rescan"),
                this.font, Theme.BTN_GREEN, Theme.GREEN, Theme.GREEN,
                () -> context.feed().refreshNow()));
        addRenderableWidget(new FlatButton(
                panelX() + 130, panelY() + panelHeight() - 26, 110, 18,
                Component.translatable("flipperino.status.settings"),
                this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE,
                context::openSettings));
        addRenderableWidget(new FlatButton(
                panelX() + 246, panelY() + panelHeight() - 26, 110, 18,
                Component.translatable("flipperino.screen.help"),
                this.font, Theme.BTN, Theme.MUTED, Theme.FAINT,
                () -> context.openHelp(this)));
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
        int right = x + w;
        Theme.panel(extractor, x, y, w, h);
        extractor.fill(x + 1, y + 1, right - 1, y + 28, Theme.HEADER);
        extractor.fill(x + 1, y + 27, right - 1, y + 28, Theme.GOLD);
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        extractor.text(this.font, Component.translatable("flipperino.screen.status"),
                x + 10, y + 8, Theme.GOLD);

        FeedStatus status = context.feed().status();
        Instant lastScan = context.feed().lastScan();
        boolean stale = stale(status, lastScan);
        int color = stale ? Theme.RED : Theme.statusColor(status);
        String label = Component.translatable(
                "flipperino.status." + status.name().toLowerCase()).getString();
        Theme.pill(extractor, this.font, label, x + 14, y + 38, color,
                Theme.withAlpha(color, 28));

        String update = lastScan == null
                ? Component.translatable("flipperino.status.never").getString()
                : age(lastScan);
        extractor.text(this.font,
                Component.translatable("flipperino.status.last_update", update),
                x + 14 + this.font.width(label) + 26, y + 41, Theme.MUTED);

        if (stale) {
            extractor.fill(x + 1, y + 56, right - 1, y + 74, Theme.RED_DARK);
            extractor.fill(x + 1, y + 56, x + 3, y + 74, Theme.RED);
            extractor.text(this.font, Component.translatable("flipperino.banner.stale"),
                    x + 10, y + 61, Theme.RED);
        }

        int rowY = y + (stale ? 84 : 60);
        rowY = row(extractor, x, right, rowY, "flipperino.status.active_bins",
                Integer.toString(context.feed().activeCount()), Theme.TEXT);
        rowY = row(extractor, x, right, rowY, "flipperino.status.local_sales",
                Integer.toString(context.feed().salesCount()), Theme.TEXT);
        rowY = row(extractor, x, right, rowY, "flipperino.status.opportunities",
                Integer.toString(context.store().size()), Theme.TEXT);
        rowY = row(extractor, x, right, rowY, "flipperino.status.watchlist",
                Integer.toString(context.watchlist().size()), Theme.GOLD);
        rowY = row(extractor, x, right, rowY, "flipperino.status.journal",
                Integer.toString(context.journal().all().size()), Theme.TEXT);
        rowY = row(extractor, x, right, rowY, "flipperino.status.scan_interval",
                context.configs().get().scanIntervalSeconds + "s / "
                        + context.configs().get().fastPollSeconds + "s", Theme.MUTED);
        rowY = row(extractor, x, right, rowY, "flipperino.status.filters",
                context.filters().path().getFileName().toString(), Theme.FAINT);
        rowY = row(extractor, x, right, rowY, "flipperino.status.backend",
                context.configs().get().serverUrl, Theme.FAINT);

        HudMetrics.Snapshot metrics = HudMetrics.snapshot();
        rowY = row(extractor, x, right, rowY, "flipperino.status.hud_cost",
                String.format(java.util.Locale.ROOT, "%.3f ms avg / %.3f ms p99 (%d)",
                        metrics.averageMs(), metrics.p99Ms(), metrics.frames()),
                metrics.p99Ms() > 0.5 ? Theme.ORANGE : Theme.GREEN);

        String error = context.feed().lastError();
        if (error != null) {
            extractor.text(this.font, Component.translatable("flipperino.status.error"),
                    x + 14, y + h - 44, Theme.RED);
            extractor.text(this.font, Component.literal(truncate(error, w - 120)),
                    x + 74, y + h - 44, Theme.RED);
        }
    }

    private int row(
            GuiGraphicsExtractor extractor,
            int x,
            int right,
            int y,
            String key,
            String value,
            int color) {
        extractor.text(this.font, Component.translatable(key), x + 14, y, Theme.FAINT);
        extractor.text(this.font, Component.literal(truncate(value, right - x - 190)),
                x + 170, y, color);
        return y + 15;
    }

    private boolean stale(FeedStatus status, Instant lastScan) {
        if (status != FeedStatus.CONNECTED || lastScan == null) {
            return true;
        }
        long limit = Math.max(180L, context.configs().get().scanIntervalSeconds * 3L);
        return Duration.between(lastScan, Instant.now()).getSeconds() > limit;
    }

    private String age(Instant instant) {
        long seconds = Math.max(0, Duration.between(instant, Instant.now()).getSeconds());
        if (seconds < 60) {
            return Component.translatable("flipperino.age.seconds", seconds).getString();
        }
        if (seconds < 3_600) {
            return Component.translatable("flipperino.age.minutes", seconds / 60).getString();
        }
        return Component.translatable("flipperino.age.hours", seconds / 3_600).getString();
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

    @Override
    public void onClose() {
        this.minecraft.setScreenAndShow(null);
    }
}
