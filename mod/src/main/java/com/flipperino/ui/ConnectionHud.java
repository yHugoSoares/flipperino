package com.flipperino.ui;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.FeedStatus;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small top-left connection indicator. */
public final class ConnectionHud implements HudElement {
    private final Supplier<FeedStatus> status;
    private final Supplier<FlipperinoConfig> config;

    public ConnectionHud(Supplier<FeedStatus> status, Supplier<FlipperinoConfig> config) {
        this.status = status;
        this.config = config;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, DeltaTracker delta) {
        FlipperinoConfig settings = config.get();
        if (!settings.showHud) {
            return;
        }

        FeedStatus current = status.get();
        int color = switch (current) {
            case CONNECTED -> 0xFF55FF55;
            case CONNECTING, RECONNECTING -> 0xFFFFAA00;
            case DISCONNECTED, STOPPED -> 0xFFFF5555;
        };
        String text = "Flipperino: " + current.label();
        extractor.text(
                Minecraft.getInstance().font,
                text,
                settings.hudX,
                settings.hudY,
                color,
                true);
    }
}
