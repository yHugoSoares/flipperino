package com.flipperino.ui;

import com.flipperino.alert.AlertSink;
import com.flipperino.config.FlipFilters;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import java.time.Instant;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** Minecraft-facing alert output. Must be called on the client thread. */
public final class MinecraftAlertSink implements AlertSink {
    private final Supplier<FlipperinoConfig> config;
    private final Supplier<FlipFilters> filters;
    private final ToastManager toasts;

    public MinecraftAlertSink(Supplier<FlipperinoConfig> config, ToastManager toasts) {
        this(config, () -> FlipFilters.defaults(), toasts);
    }

    public MinecraftAlertSink(
            Supplier<FlipperinoConfig> config,
            Supplier<FlipFilters> filters,
            ToastManager toasts) {
        this.config = config;
        this.filters = filters;
        this.toasts = toasts;
    }

    @Override
    public void chatAlert(Opportunity opportunity, String text) {
        FlipperinoConfig settings = config.get();
        FlipFilters activeFilters = filters.get();
        AlertViewModel view = AlertViewModel.from(opportunity, Instant.now());
        if (settings.chatAlerts && activeFilters.mod.chat) {
            for (Component line : ChatCards.alert(view, settings.chatDetail, activeFilters)) {
                Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(line);
            }
        }
        if (settings.toastEnabled) {
            toasts.push(view, settings.toastSeconds);
        }
    }

    @Override
    public void playPing() {
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.0f));
    }

    @Override
    public void statusChanged(FeedStatus status) {
        Minecraft.getInstance().gui.hud.getChat()
                .addClientSystemMessage(ChatCards.status(status));
    }
}
