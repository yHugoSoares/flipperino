package com.flipperino.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.function.Consumer;

/** The five top-level tabs shared by every menu screen. */
public final class Tabs {
    public enum Tab {
        FLIPS("flipperino.tab.flips"),
        WATCHLIST("flipperino.tab.watchlist"),
        JOURNAL("flipperino.tab.journal"),
        SETTINGS("flipperino.tab.settings"),
        STATUS("flipperino.tab.status");

        private final String key;

        Tab(String key) {
            this.key = key;
        }
    }

    public static final int BAR_HEIGHT = 30;

    private Tabs() {
    }

    public static void add(
            Screen screen,
            Font font,
            UiContext context,
            Tab active,
            Consumer<FlatButton> adder) {
        int width = Math.min(screen.width - 24, 760);
        int left = (screen.width - width) / 2;
        int gap = 4;
        int tabWidth = (width - gap * 4) / 5;
        int y = 6;
        for (Tab tab : Tab.values()) {
            boolean selected = tab == active;
            int x = left + (tabWidth + gap) * tab.ordinal();
            FlatButton button = new FlatButton(
                    x, y, tabWidth, 20,
                    Component.translatable(tab.key),
                    font,
                    selected ? Theme.BTN_ACTIVE : Theme.BTN,
                    selected ? Theme.TEXT : Theme.MUTED,
                    selected ? Theme.GOLD : Theme.FAINT,
                    () -> context.open(tab));
            button.setUnderline(selected);
            adder.accept(button);
        }
    }

    public static int contentTop() {
        return BAR_HEIGHT + 4;
    }

    public static void drawBackdrop(GuiGraphicsExtractor extractor, int width, int height) {
        Theme.dim(extractor, width, height);
    }
}
