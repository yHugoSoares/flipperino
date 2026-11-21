package com.flipperino.ui;

import com.flipperino.alert.AlertSink;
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

    public MinecraftAlertSink(Supplier<FlipperinoConfig> config) {
        this.config = config;
    }

    @Override
    public void chatAlert(Opportunity opportunity, String text) {
        Minecraft client = Minecraft.getInstance();
        String detail = config.get().chatDetail;
        for (Component line : ChatCards.alert(opportunity, Instant.now(), detail)) {
            client.gui.hud.getChat().addClientSystemMessage(line);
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
