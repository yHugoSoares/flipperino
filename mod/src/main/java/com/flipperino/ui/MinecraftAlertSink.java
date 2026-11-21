package com.flipperino.ui;

import com.flipperino.alert.AlertSink;
import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;

/** Minecraft-facing alert output. Must be called on the client thread. */
public final class MinecraftAlertSink implements AlertSink {
    @Override
    public void chatAlert(Opportunity opportunity, String text) {
        Minecraft client = Minecraft.getInstance();
        MutableComponent body = Component.literal(text)
                .withStyle(Style.EMPTY
                        .withClickEvent(new ClickEvent.RunCommand(
                                "/flipperino open " + opportunity.auctionId()))
                        .withHoverEvent(new HoverEvent.ShowText(
                                Component.literal("Open auction (you buy manually)"))));
        MutableComponent line = Component.literal("[Flipperino] ")
                .withStyle(ChatFormatting.GOLD)
                .append(body);
        client.gui.hud.getChat().addClientSystemMessage(line);
    }

    @Override
    public void playPing() {
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.0f));
    }

    @Override
    public void statusChanged(FeedStatus status) {
        ChatFormatting color = switch (status) {
            case CONNECTED -> ChatFormatting.GREEN;
            case CONNECTING, RECONNECTING -> ChatFormatting.YELLOW;
            case DISCONNECTED, STOPPED -> ChatFormatting.RED;
        };
        Component line = Component.literal("[Flipperino] ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal("feed " + status.label()).withStyle(color));
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(line);
    }
}
