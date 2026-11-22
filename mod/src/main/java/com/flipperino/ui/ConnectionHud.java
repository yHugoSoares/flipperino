package com.flipperino.ui;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.FeedStatus;
import com.flipperino.util.Coins;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Top-right status icon and a stack of at most three dismissible toasts. */
public final class ConnectionHud implements HudElement {
    private static final Logger LOGGER = LoggerFactory.getLogger("flipperino/hud");
    private static final int TOAST_WIDTH = 250;
    private static final int TOAST_HEIGHT = 46;
    private static final int TOAST_GAP = 4;
    private static final int STATUS_HEIGHT = 12;

    private final Supplier<FeedStatus> status;
    private final Supplier<Instant> lastScan;
    private final Supplier<FlipperinoConfig> config;
    private final ToastManager toasts;
    private boolean wasLeftDown;
    private int frames;

    public ConnectionHud(
            Supplier<FeedStatus> status,
            Supplier<Instant> lastScan,
            Supplier<FlipperinoConfig> config,
            ToastManager toasts) {
        this.status = status;
        this.lastScan = lastScan;
        this.config = config;
        this.toasts = toasts;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, DeltaTracker delta) {
        long started = System.nanoTime();
        FlipperinoConfig settings = config.get();
        if (!settings.showHud) {
            return;
        }
        Theme.setColorblind(settings.colorblind);

        Minecraft client = Minecraft.getInstance();
        float scale = Math.max(0.75f, Math.min(1.5f, settings.hudScale / 100.0f));
        float anchorX = extractor.guiWidth() - settings.hudX;
        float anchorY = settings.hudY;

        extractor.pose().pushMatrix();
        extractor.pose().translate(anchorX, anchorY);
        extractor.pose().scale(scale, scale);

        drawStatus(extractor, settings);
        List<ToastManager.Toast> toastsNow =
                toasts.active(System.currentTimeMillis());
        for (int index = 0; index < toastsNow.size(); index++) {
            drawToast(extractor, toastsNow.get(index), index);
        }
        extractor.pose().popMatrix();

        handleClicks(client, toastsNow, anchorX, anchorY, scale);
        HudMetrics.record(System.nanoTime() - started);
        frames++;
        if (frames % 600 == 0) {
            HudMetrics.Snapshot snapshot = HudMetrics.snapshot();
            LOGGER.info("hud frame cost: {} ms avg, {} ms p99 over {} frames",
                    String.format(java.util.Locale.ROOT, "%.3f", snapshot.averageMs()),
                    String.format(java.util.Locale.ROOT, "%.3f", snapshot.p99Ms()),
                    snapshot.frames());
        }
    }

    private void drawStatus(GuiGraphicsExtractor extractor, FlipperinoConfig settings) {
        FeedStatus current = status.get();
        int color = Theme.statusColor(current);
        String label = Component.translatable(
                "flipperino.status." + current.name().toLowerCase()).getString();
        String age = relative(lastScan.get());
        String text = label + " · " + age;
        int width = Minecraft.getInstance().font.width(text);
        int x = -width - 6;
        extractor.fill(x - 6, 3, x - 2, 7, color);
        extractor.text(Minecraft.getInstance().font, Component.literal(text),
                x, 1, color, true);
    }

    private void drawToast(
            GuiGraphicsExtractor extractor,
            ToastManager.Toast toast,
            int index) {
        AlertViewModel view = toast.view();
        int x = -TOAST_WIDTH;
        int y = STATUS_HEIGHT + TOAST_GAP + index * (TOAST_HEIGHT + TOAST_GAP);
        int confidence = Theme.confidenceColor(view.confidence());

        extractor.fill(x, y, x + TOAST_WIDTH, y + TOAST_HEIGHT, Theme.PANEL);
        Theme.border(extractor, x, y, TOAST_WIDTH, TOAST_HEIGHT, Theme.BORDER_LIGHT);
        extractor.fill(x, y, x + 3, y + TOAST_HEIGHT, confidence);

        extractor.text(Minecraft.getInstance().font,
                Component.literal(truncate(view.itemName(), 150)),
                x + 8, y + 5, Theme.TEXT);
        String confidenceLabel = Component.translatable(view.confidenceKey()).getString();
        extractor.text(Minecraft.getInstance().font, Component.literal(confidenceLabel),
                x + TOAST_WIDTH - 8 - Minecraft.getInstance().font.width(confidenceLabel),
                y + 5, confidence);

        String buy = Coins.compact(view.buyPrice());
        String resale = Coins.compact(view.resaleMedian());
        int cursor = x + 8;
        extractor.text(Minecraft.getInstance().font,
                Component.translatable("flipperino.toast.buy", buy), cursor, y + 17,
                Theme.MUTED);
        cursor += Minecraft.getInstance().font.width(
                Component.translatable("flipperino.toast.buy", buy)) + 4;
        extractor.text(Minecraft.getInstance().font,
                Component.translatable("flipperino.toast.sell", resale), cursor, y + 17,
                Theme.BLUE);

        String profit = (view.profitMedian() >= 0 ? "+" : "-")
                + Coins.compact(Math.abs(view.profitMedian()));
        String margin = Math.round(view.margin() * 100) + "%";
        extractor.text(Minecraft.getInstance().font,
                Component.translatable("flipperino.toast.profit", profit, margin),
                x + 8, y + 29, Theme.profitColor(view.profitMedian()));

        String age = ageText(view.dataAgeSeconds());
        extractor.text(Minecraft.getInstance().font, Component.literal(age),
                x + TOAST_WIDTH - 8 - Minecraft.getInstance().font.width(age),
                y + 29, Theme.FAINT);
    }

    private void handleClicks(
            Minecraft client,
            List<ToastManager.Toast> toastsNow,
            float anchorX,
            float anchorY,
            float scale) {
        boolean down = client.mouseHandler.isLeftPressed();
        boolean pressed = down && !wasLeftDown;
        wasLeftDown = down;
        if (!pressed || client.gui.screen() != null || toastsNow.isEmpty()) {
            return;
        }
        double guiX = client.mouseHandler.xpos()
                * client.getWindow().getGuiScaledWidth()
                / Math.max(1, client.getWindow().getScreenWidth());
        double guiY = client.mouseHandler.ypos()
                * client.getWindow().getGuiScaledHeight()
                / Math.max(1, client.getWindow().getScreenHeight());

        for (int index = 0; index < toastsNow.size(); index++) {
            float localX = (float) ((guiX - anchorX) / scale);
            float localY = (float) ((guiY - anchorY) / scale);
            float toastY = STATUS_HEIGHT + TOAST_GAP + index * (TOAST_HEIGHT + TOAST_GAP);
            if (localX >= -TOAST_WIDTH && localX <= 0
                    && localY >= toastY && localY <= toastY + TOAST_HEIGHT) {
                toasts.dismiss(toastsNow.get(index).auctionId());
                return;
            }
        }
    }

    private static String relative(Instant instant) {
        if (instant == null) {
            return "-";
        }
        long seconds = Math.max(0, Duration.between(instant, Instant.now()).getSeconds());
        if (seconds < 60) {
            return Component.translatable("flipperino.age.short_seconds", seconds).getString();
        }
        if (seconds < 3_600) {
            return Component.translatable("flipperino.age.short_minutes", seconds / 60)
                    .getString();
        }
        return Component.translatable("flipperino.age.short_hours", seconds / 3_600).getString();
    }

    private String ageText(long seconds) {
        if (seconds < 0) {
            return Component.translatable("flipperino.age.unknown").getString();
        }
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
        if (Minecraft.getInstance().font.width(text) <= maxWidth) {
            return text;
        }
        String result = text;
        while (result.length() > 1
                && Minecraft.getInstance().font.width(result + "...") > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "...";
    }
}
