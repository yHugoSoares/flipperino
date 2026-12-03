package com.flipperino.ui;

import com.flipperino.config.FlipFilters;
import com.flipperino.feed.FeedStatus;
import com.flipperino.util.Coins;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** One-line chat alert with the full breakdown on hover. */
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

    /** Chat alert in the configured style. Hover shows the full breakdown on every line. */
    public static List<Component> alert(AlertViewModel view, String detail) {
        return alert(view, detail, FlipFilters.defaults());
    }

    public static List<Component> alert(
            AlertViewModel view,
            String detail,
            FlipFilters filters) {
        ChatFormatting profitColor = view.profitMedian() >= 0 ? GREEN : RED;
        ChatFormatting confidenceColor = confidenceColor(view.confidence());

        Component item = Component.literal(view.itemName()).withStyle(WHITE);
        Component profit = Component.literal(signed(view.profitMedian()))
                .withStyle(profitColor, ChatFormatting.BOLD);
        Component margin = Component.literal(percent(view.margin())).withStyle(profitColor);
        Component confidence = Component.translatable(view.confidenceKey())
                .withStyle(confidenceColor, ChatFormatting.BOLD);
        Component open = Component.translatable("flipperino.chat.view")
                .withStyle(style -> style
                        .withColor(GREEN)
                        .withBold(true)
                        .withClickEvent(new ClickEvent.RunCommand(
                                "/flipperino open " + view.auctionId()))
                        .withHoverEvent(new HoverEvent.ShowText(tooltip(view))));

        List<Component> actions = new ArrayList<>(3);
        if (filters.visibility.links) {
            if (filters.visibility.sellerOpenBtn) {
                actions.add(open);
            }
            actions.add(action("[Why]", AQUA, "/flipperino why " + view.auctionId(),
                    "Open the valuation breakdown."));
            actions.add(action("[Watch]", GOLD, "/flipperino watch " + view.auctionId(),
                    "Add or remove this auction from the watchlist."));
        }

        MutableComponent header = prefix();
        if (filters.mod.format != null && !filters.mod.format.isBlank()) {
            header.append(Component.literal(applyFormat(filters.mod.format, view, filters))
                    .withStyle(WHITE));
        } else {
            header.append(Component.literal("FLIP ").withStyle(GOLD, ChatFormatting.BOLD))
                    .append(item);
            if (filters.visibility.estProfit) {
                header.append(Component.literal("  ")).append(profit);
                if (filters.visibility.profitPercent) {
                    header.append(Component.literal(" ")).append(margin);
                }
            }
        }

        List<Component> optional = new ArrayList<>();
        if (filters.visibility.lbin) {
            optional.add(field("lbin", amount(view.lowestBin(), filters, AQUA)));
        }
        if (filters.visibility.slbin && view.secondLowestBin() > 0) {
            optional.add(field("next", amount(view.secondLowestBin(), filters, AQUA)));
        }
        if (filters.visibility.medPrice && view.medianPrice() > 0) {
            optional.add(field("med", amount(view.medianPrice(), filters, AQUA)));
        }
        if (filters.visibility.volume) {
            optional.add(field("vol", Component.literal(Integer.toString(view.volume()))
                    .withStyle(WHITE)));
        }
        if (filters.visibility.seller && !view.sellerUuid().isBlank()) {
            optional.add(field("seller", Component.literal(shortId(view.sellerUuid()))
                    .withStyle(GRAY)));
        }
        if (filters.mod.countdown) {
            optional.add(field("ends", remaining(view.endsInSeconds())));
        }
        int extraLimit = Math.max(0, Math.min(filters.visibility.extraFields, optional.size()));

        List<Component> fields = new ArrayList<>();
        if (filters.visibility.cost) {
            fields.add(field("buy", amount(view.buyPrice(), filters, GRAY)));
        }
        if (filters.visibility.estProfit) {
            fields.add(field("sell", amount(view.resaleMedian(), filters, AQUA)));
        }
        fields.addAll(optional.subList(0, extraLimit));

        String mode = detail == null ? "normal" : detail.toLowerCase(java.util.Locale.ROOT);
        MutableComponent numbers = Component.empty();
        for (int i = 0; i < fields.size(); i++) {
            numbers.append(Component.literal(i == 0 ? "  " : " · ").withStyle(DARK))
                    .append(fields.get(i));
        }
        if (!"detailed".equals(mode)) {
            numbers.append(Component.literal(fields.isEmpty() ? "  " : " · ").withStyle(DARK))
                    .append(confidence);
        }

        MutableComponent meta = Component.literal("  ").withStyle(DARK)
                .append(confidence);
        if (!view.warnings().isEmpty()) {
            meta.append(Component.literal(" · ").withStyle(DARK))
                    .append(warnings(view));
        }
        appendActions(meta, actions);

        List<Component> lines = new ArrayList<>(3);
        if ("simplified".equals(mode)) {
            appendActions(header, actions.isEmpty() ? List.of() : List.of(actions.get(0)));
            lines.add(hover(header, view));
            return lines;
        }
        if (!"detailed".equals(mode)) {
            appendActions(header, actions.isEmpty() ? List.of() : List.of(actions.get(0)));
            lines.add(hover(header, view));
            lines.add(hover(numbers, view));
            return lines;
        }

        lines.add(hover(header, view));
        lines.add(hover(numbers, view));
        lines.add(hover(meta, view));
        return lines;
    }

    private static void appendActions(MutableComponent line, List<Component> actions) {
        if (actions.isEmpty()) {
            return;
        }
        line.append(Component.literal("  "));
        for (int i = 0; i < actions.size(); i++) {
            if (i > 0) {
                line.append(Component.literal(" "));
            }
            line.append(actions.get(i));
        }
    }

    private static Component field(String label, Component value) {
        return Component.literal(label + " ").withStyle(DARK).append(value);
    }

    private static Component amount(long value, FlipFilters filters, ChatFormatting color) {
        String text = filters.mod.shortNumbers ? Coins.compact(value) : Coins.format(value);
        return Component.literal(text).withStyle(color);
    }

    private static String shortId(String value) {
        return value.length() <= 8 ? value : value.substring(0, 8);
    }

    private static String applyFormat(String format, AlertViewModel view, FlipFilters filters) {
        return format
                .replace("{item}", view.itemName())
                .replace("{cost}", amountText(view.buyPrice(), filters))
                .replace("{profit}", signed(view.profitMedian()))
                .replace("{percent}", percent(view.margin()))
                .replace("{confidence}", view.confidence())
                .replace("{lbin}", amountText(view.lowestBin(), filters))
                .replace("{slbin}", amountText(view.secondLowestBin(), filters))
                .replace("{med}", amountText(view.medianPrice(), filters))
                .replace("{volume}", Integer.toString(view.volume()))
                .replace("{seller}", view.sellerUuid())
                .replace("{ends}", remaining(view.endsInSeconds()).getString());
    }

    private static String amountText(long value, FlipFilters filters) {
        return filters.mod.shortNumbers ? Coins.compact(value) : Coins.format(value);
    }

    private static Component hover(MutableComponent line, AlertViewModel view) {
        return line.withStyle(style -> style.withHoverEvent(
                new HoverEvent.ShowText(tooltip(view))));
    }

    private static Component remaining(Long seconds) {
        if (seconds == null) {
            return Component.translatable("flipperino.age.unknown");
        }
        if (seconds <= 0) {
            return Component.translatable("flipperino.duration.ending");
        }
        if (seconds < 60) {
            return Component.translatable("flipperino.duration.under_minute");
        }
        long minutes = seconds / 60;
        if (minutes < 60) {
            return Component.translatable("flipperino.duration.minutes", minutes);
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return Component.translatable("flipperino.duration.hours_minutes",
                    hours, minutes % 60);
        }
        return Component.translatable("flipperino.duration.days", hours / 24);
    }

    public static MutableComponent status(FeedStatus status) {
        ChatFormatting color = switch (status) {
            case CONNECTED -> GREEN;
            case CONNECTING, RECONNECTING -> YELLOW;
            case DISCONNECTED, STOPPED -> RED;
        };
        return prefix().append(Component.translatable("flipperino.status.scanner").withStyle(GRAY))
                .append(Component.literal(" ")).append(Component.literal(status.label())
                        .withStyle(color));
    }

    public static MutableComponent commandHelp(String command, String description) {
        return Component.literal("  ")
                .append(Component.literal(command).withStyle(GOLD))
                .append(Component.literal("  " + description).withStyle(GRAY));
    }

    private static Component tooltip(AlertViewModel view) {
        MutableComponent text = Component.empty();
        addLine(text, Component.literal(view.itemName())
                .withStyle(WHITE, ChatFormatting.BOLD));
        addLine(text, Component.translatable("flipperino.chat.hover.buy",
                exact(view.buyPrice(), GRAY)));
        addLine(text, Component.translatable("flipperino.chat.hover.resale",
                Component.translatable("flipperino.chat.hover.resale.value",
                        exact(view.resaleLow(), AQUA),
                        exact(view.resaleMedian(), AQUA),
                        exact(view.resaleHigh(), AQUA))));
        addLine(text, Component.translatable("flipperino.chat.hover.net",
                Component.translatable("flipperino.chat.hover.net.value",
                        signedComponent(view.profitLow(), profitColor(view.profitLow())),
                        signedComponent(view.profitHigh(), profitColor(view.profitHigh())),
                        signedComponent(view.profitMedian(),
                                profitColor(view.profitMedian())))));
        addLine(text, Component.translatable("flipperino.chat.hover.fees",
                Component.translatable("flipperino.chat.hover.fees.value",
                        exact(view.listingFee(), YELLOW),
                        exact(view.collectionTax(), YELLOW))));
        addLine(text, Component.translatable("flipperino.chat.hover.confidence",
                Component.translatable(view.confidenceKey())
                        .withStyle(confidenceColor(view.confidence()))));
        addLine(text, Component.translatable("flipperino.chat.hover.data",
                age(view.dataAgeSeconds())));
        if (view.endsInSeconds() != null) {
            addLine(text, Component.translatable("flipperino.chat.hover.ends",
                    remaining(view.endsInSeconds())));
        }
        if (!view.warnings().isEmpty()) {
            addLine(text, Component.translatable("flipperino.chat.hover.warnings",
                    warnings(view)));
        }
        addLine(text, Component.translatable("flipperino.chat.hover.disclaimer")
                .withStyle(DARK, ChatFormatting.ITALIC));
        return text;
    }

    private static Component warnings(AlertViewModel view) {
        MutableComponent joined = Component.empty();
        boolean first = true;
        for (String code : view.warnings()) {
            if (!first) {
                joined.append(Component.literal(", ").withStyle(DARK));
            }
            String key = view.warningKey(code);
            joined.append("flipperino.warning.unknown".equals(key)
                    ? Component.translatable(key, Component.literal(code))
                    : Component.translatable(key));
            first = false;
        }
        return joined;
    }

    private static Component action(
            String label, ChatFormatting color, String command, String tooltip) {
        return Component.literal(label).withStyle(Style.EMPTY
                .withColor(color)
                .withBold(true)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(
                        Component.literal(tooltip).withStyle(GRAY))));
    }

    private static void addLine(MutableComponent text, Component line) {
        if (!text.getString().isEmpty()) {
            text.append(Component.literal("\n"));
        }
        text.append(line);
    }

    private static Component exact(long value, ChatFormatting color) {
        return Component.translatable("flipperino.unit.coins",
                Component.literal(String.format(Locale.ROOT, "%,d", value))
                        .withStyle(color));
    }

    private static Component signedComponent(long value, ChatFormatting color) {
        return Component.literal(signed(value)).withStyle(color);
    }

    private static Component age(long seconds) {
        if (seconds < 0) {
            return Component.translatable("flipperino.age.unknown");
        }
        if (seconds < 60) {
            return Component.translatable("flipperino.age.seconds", seconds);
        }
        if (seconds < 3_600) {
            return Component.translatable("flipperino.age.minutes", seconds / 60);
        }
        if (seconds < 86_400) {
            return Component.translatable("flipperino.age.hours", seconds / 3_600);
        }
        return Component.translatable("flipperino.age.days", seconds / 86_400);
    }

    private static String signed(long value) {
        return (value >= 0 ? "+" : "-") + Coins.compact(Math.abs(value));
    }

    private static String percent(double margin) {
        return String.format(Locale.ROOT, "%.0f%%", margin * 100.0);
    }

    private static ChatFormatting confidenceColor(String confidence) {
        return switch (confidence) {
            case "high" -> GREEN;
            case "low" -> RED;
            default -> YELLOW;
        };
    }

    private static ChatFormatting profitColor(long profit) {
        return profit >= 0 ? GREEN : RED;
    }
}
