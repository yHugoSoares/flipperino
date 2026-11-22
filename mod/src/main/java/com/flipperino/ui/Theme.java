package com.flipperino.ui;

import com.flipperino.feed.FeedStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Shared palette and drawing helpers so every Flipperino screen looks the same. */
public final class Theme {
    public static final int BACKDROP = 0xD9060A0F;
    public static final int PANEL = 0xFF0E131A;
    public static final int PANEL_ALT = 0xFF1A2330;
    public static final int HEADER = 0xFF0A0F15;
    public static final int ROW_A = 0xFF111823;
    public static final int ROW_B = 0xFF0D141D;
    public static final int BORDER = 0xFF2E3B4E;
    public static final int BORDER_LIGHT = 0xFF4A5F7A;

    public static final int TEXT = 0xFFE8EEF6;
    public static final int MUTED = 0xFFA3B1C2;
    public static final int FAINT = 0xFF71808F;

    public static final int GOLD = 0xFFFFC857;
    public static final int GREEN = 0xFF3FD07A;
    public static final int GREEN_DARK = 0xFF14361F;
    public static final int ORANGE = 0xFFFFA23A;
    public static final int ORANGE_DARK = 0xFF3A2410;
    public static final int RED = 0xFFFF5C6C;
    public static final int RED_DARK = 0xFF3A151B;
    public static final int BLUE = 0xFF58A6FF;
    public static final int BLUE_DARK = 0xFF12263F;
    public static final int PURPLE = 0xFFBC8CFF;
    public static final int PURPLE_DARK = 0xFF241A38;
    public static final int MAGENTA = 0xFFFF6FB5;
    public static final int MAGENTA_DARK = 0xFF3A1526;
    public static final int CYAN = 0xFF4DD8FF;
    public static final int CYAN_DARK = 0xFF0F2E3A;

    public static final int BTN = 0xFF232F3F;
    public static final int BTN_ACTIVE = 0xFF2A4A6E;
    public static final int BTN_BLUE = 0xFF1D3B5C;
    public static final int BTN_GREEN = 0xFF1B4A31;
    public static final int BTN_RED = 0xFF4A1F27;
    public static final int BTN_GOLD = 0xFF4A3A14;

    private static volatile boolean colorblind;

    private Theme() {
    }

    public static void setColorblind(boolean enabled) {
        colorblind = enabled;
    }

    public static boolean colorblind() {
        return colorblind;
    }

    public static void border(
            GuiGraphicsExtractor extractor,
            int x,
            int y,
            int width,
            int height,
            int color) {
        extractor.fill(x, y, x + width, y + 1, color);
        extractor.fill(x, y + height - 1, x + width, y + height, color);
        extractor.fill(x, y, x + 1, y + height, color);
        extractor.fill(x + width - 1, y, x + width, y + height, color);
    }

    public static void panel(
            GuiGraphicsExtractor extractor,
            int x,
            int y,
            int width,
            int height) {
        extractor.fill(x, y, x + width, y + height, PANEL);
        border(extractor, x, y, width, height, BORDER);
    }

    /** Draws a colored label with a padded background. Returns the width consumed. */
    public static int pill(
            GuiGraphicsExtractor extractor,
            Font font,
            String text,
            int x,
            int y,
            int foreground,
            int background) {
        int width = font.width(text) + 8;
        extractor.fill(x, y, x + width, y + 12, background);
        border(extractor, x, y, width, 12, withAlpha(foreground, 90));
        extractor.text(font, Component.literal(text), x + 4, y + 2, foreground);
        return width;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static int lighten(int color, float amount) {
        int a = (color >>> 24) & 0xFF;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        r = Math.min(255, (int) (r + (255 - r) * amount));
        g = Math.min(255, (int) (g + (255 - g) * amount));
        b = Math.min(255, (int) (b + (255 - b) * amount));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int confidenceColor(String confidence) {
        if (colorblind) {
            return switch (confidence) {
                case "high" -> CYAN;
                case "med" -> GOLD;
                default -> MAGENTA;
            };
        }
        return switch (confidence) {
            case "high" -> GREEN;
            case "med" -> ORANGE;
            default -> RED;
        };
    }

    public static int confidenceBackground(String confidence) {
        if (colorblind) {
            return switch (confidence) {
                case "high" -> CYAN_DARK;
                case "med" -> BTN_GOLD;
                default -> MAGENTA_DARK;
            };
        }
        return switch (confidence) {
            case "high" -> GREEN_DARK;
            case "med" -> ORANGE_DARK;
            default -> RED_DARK;
        };
    }

    public static int profitColor(long profit) {
        return profit >= 0 ? GREEN : RED;
    }

    public static int statusColor(FeedStatus status) {
        return switch (status) {
            case CONNECTED -> GREEN;
            case CONNECTING, RECONNECTING -> ORANGE;
            case DISCONNECTED, STOPPED -> RED;
        };
    }

    public static void dim(GuiGraphicsExtractor extractor, int width, int height) {
        extractor.fill(0, 0, width, height, BACKDROP);
    }
}
