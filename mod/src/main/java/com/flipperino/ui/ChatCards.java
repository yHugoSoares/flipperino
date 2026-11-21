package com.flipperino.ui;

import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import com.flipperino.util.AuctionIds;
import com.flipperino.util.Coins;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Chat card formatting: every message is compact, colored and clickable. */
public final class ChatCards {
    private static final ChatFormatting GOLD = ChatFormatting.GOLD;
    private static final ChatFormatting GRAY = ChatFormatting.GRAY;
    private static final ChatFormatting DARK = ChatFormatting.DARK_GRAY;
    private static final ChatFormatting GREEN = ChatFormatting.GREEN;
    private static final ChatFormatting RED = ChatFormatting.RED;
    private static final ChatFormatting AQUA = ChatFormatting.AQUA;
    private static final ChatFormatting WHITE = ChatFormatting.WHITE;
    private static final ChatFormatting YELLOW = ChatFormatting.YELLOW;

    private ChatCards() {
    }

    public static MutableComponent prefix() {
        return Component.literal("» ").withStyle(GOLD);
    }

    public static MutableComponent line(String text, ChatFormatting color) {
        return prefix().append(Component.literal(text).withStyle(color));
    }

    public static List<Component> alert(Opportunity opportunity, Instant now, String detail) {
        String mode = detail == null ? "normal" : detail.toLowerCase(Locale.ROOT);
        String name = opportunity.item().name();
        if (name == null || name.isBlank()) {
            name = opportunity.item().itemId();
        }
        if (name.length() > 52) {
            name = name.substring(0, 49) + "...";
        }

        long profit = opportunity.netProfit();
        ChatFormatting profitColor = profit >= 0 ? GREEN : RED;
        String percent = String.format(Locale.ROOT, "%.0f%%", opportunity.margin() * 100.0);
        String auctionId = opportunity.auctionId();
        boolean clickable = AuctionIds.isValid(auctionId);
        MutableComponent open = action("[Open]", GREEN,
                clickable ? "/flipperino open " + auctionId : null,
                "Open the auction. You still buy manually.");
        List<Component> lines = new ArrayList<>(3);

        if ("simplified".equals(mode)) {
            lines.add(prefix()
                    .append(Component.literal(name).withStyle(WHITE))
                    .append(Component.literal((profit >= 0 ? "  +" : "  -")
                                    + Coins.compact(Math.abs(profit)))
                            .withStyle(profitColor, ChatFormatting.BOLD))
                    .append(Component.literal("  ")).append(open));
            return lines;
        }

        MutableComponent header = prefix()
                .append(Component.literal("FLIP ").withStyle(GOLD, ChatFormatting.BOLD))
                .append(Component.literal(name).withStyle(WHITE))
                .append(Component.literal((profit >= 0 ? "  +" : "  -")
                                + Coins.compact(Math.abs(profit)))
                        .withStyle(profitColor, ChatFormatting.BOLD))
                .append(Component.literal(" " + percent).withStyle(profitColor));

        MutableComponent numbers = Component.literal("  buy ").withStyle(DARK)
                .append(Component.literal(Coins.compact(opportunity.buyPrice())).withStyle(GRAY))
                .append(Component.literal("  ->  ").withStyle(GOLD))
                .append(Component.literal("sell ").withStyle(DARK))
                .append(Component.literal(Coins.compact(opportunity.resale().median()))
                        .withStyle(AQUA));

        if ("normal".equals(mode)) {
            header.append(Component.literal("  ")).append(open);
            lines.add(header);
            lines.add(numbers
                    .append(Component.literal("  ·  ").withStyle(DARK))
                    .append(Component.literal(opportunity.confidence())
                            .withStyle(confidenceColor(opportunity.confidence())))
                    .append(Component.literal(" · ends ").withStyle(GRAY))
                    .append(Component.literal(remaining(opportunity.endsAtInstant(), now))
                            .withStyle(GRAY)));
            return lines;
        }

        MutableComponent actions = Component.literal("  ")
                .append(open)
                .append(action("[Why]", AQUA,
                        clickable ? "/flipperino why " + auctionId : null,
                        "Open the valuation breakdown."))
                .append(action("[Watch]", GOLD,
                        clickable ? "/flipperino watch " + auctionId : null,
                        "Add or remove this auction from the watchlist."));

        MutableComponent meta = Component.literal("  ").withStyle(DARK)
                .append(Component.literal(opportunity.confidence())
                        .withStyle(confidenceColor(opportunity.confidence())))
                .append(Component.literal(" · ends ").withStyle(GRAY))
                .append(Component.literal(remaining(opportunity.endsAtInstant(), now))
                        .withStyle(GRAY));
        if (!opportunity.riskFlags().isEmpty()) {
            meta.append(Component.literal(" · " + String.join(", ", opportunity.riskFlags()))
                    .withStyle(YELLOW));
        }
        meta.append(actions);

        lines.add(header);
        lines.add(numbers);
        lines.add(meta);
        return lines;
    }

    public static MutableComponent status(FeedStatus status) {
        ChatFormatting color = switch (status) {
            case CONNECTED -> GREEN;
            case CONNECTING, RECONNECTING -> YELLOW;
            case DISCONNECTED, STOPPED -> RED;
        };
        return prefix().append(Component.literal("scanner ").withStyle(GRAY))
                .append(Component.literal(status.label()).withStyle(color));
    }

    public static MutableComponent commandHelp(String command, String description) {
        return Component.literal("  ")
                .append(Component.literal(command).withStyle(GOLD))
                .append(Component.literal("  " + description).withStyle(GRAY));
    }

    private static MutableComponent action(
            String label, ChatFormatting color, String command, String tooltip) {
        Style style = Style.EMPTY
                .withColor(color)
                .withBold(true)
                .withHoverEvent(new HoverEvent.ShowText(
                        Component.literal(tooltip).withStyle(GRAY)));
        if (command != null) {
            style = style.withClickEvent(new ClickEvent.RunCommand(command));
        }
        return Component.literal(label).withStyle(style);
    }

    private static ChatFormatting confidenceColor(String confidence) {
        return switch (confidence) {
            case "high" -> GREEN;
            case "med" -> ChatFormatting.GOLD;
            default -> RED;
        };
    }

    static String remaining(Instant endsAt, Instant now) {
        if (endsAt == null) {
            return "?";
        }
        long seconds = java.time.Duration.between(now, endsAt).getSeconds();
        if (seconds <= 0) {
            return "ending";
        }
        if (seconds < 60) {
            return "<1m";
        }
        long minutes = seconds / 60;
        if (minutes < 60) {
            return minutes + "m";
        }
        long hours = minutes / 60;
        return hours < 24 ? hours + "h" : (hours / 24) + "d";
    }
}
