package com.flipperino.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** In-game help page, reachable from the menu rail. */
public final class HelpScreen extends Screen {
    private static final int MAX_PANEL = 520;
    private static final String[][] COMMANDS = {
            {"/flipperino", "open this menu"},
            {"/flipperino list", "open the flip board"},
            {"/flipperino settings", "scanner and filters"},
            {"/flipperino journal", "trade journal"},
            {"/flipperino why <id>", "full valuation breakdown"},
            {"/flipperino open <id>", "open an auction you still buy manually"},
            {"/flipperino watch <id>", "toggle the watchlist"},
            {"/flipperino status", "scanner and sales counts"},
            {"/flipperino scan", "force a full scan"},
            {"/flipperino dnd", "toggle do not disturb"},
    };

    private final Screen parent;

    public HelpScreen(Screen parent) {
        super(Component.literal("Help"));
        this.parent = parent;
    }

    private int panelWidth() {
        return Math.min(this.width - 24, MAX_PANEL);
    }

    private int panelHeight() {
        return Math.min(this.height - 20, 400);
    }

    private int panelX() {
        return (this.width - panelWidth()) / 2;
    }

    private int panelY() {
        return Math.max(10, (this.height - panelHeight()) / 2);
    }

    @Override
    protected void init() {
        super.init();
        int width = Math.max(80, Math.min(120, (panelWidth() - 36) / 2));
        addRenderableWidget(new FlatButton(
                panelX() + (panelWidth() - width) / 2,
                panelY() + panelHeight() - 26,
                width, 18, Component.literal("Back"),
                this.font, Theme.BTN, Theme.TEXT, Theme.FAINT, this::close));
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            float delta) {
        super.extractRenderState(extractor, mouseX, mouseY, delta);

        Theme.dim(extractor, this.width, this.height);
        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int ph = panelHeight();
        int right = px + pw;
        Theme.panel(extractor, px, py, pw, ph);

        extractor.fill(px + 1, py + 1, right - 1, py + 28, Theme.HEADER);
        extractor.fill(px + 1, py + 27, right - 1, py + 28, Theme.GOLD);
        extractor.text(this.font, Component.literal("HELP"), px + 12, py + 8, Theme.GOLD);
        extractor.text(this.font, Component.literal("display-only · never auto-buys"),
                right - 12 - this.font.width("display-only · never auto-buys"), py + 9,
                Theme.FAINT);

        int y = py + 38;
        extractor.text(this.font, Component.literal("COMMANDS"), px + 14, y, Theme.FAINT);
        y += 14;
        for (String[] command : COMMANDS) {
            if (y > py + ph - 60) {
                break;
            }
            extractor.text(this.font, Component.literal(command[0]), px + 14, y, Theme.GOLD);
            extractor.text(this.font, Component.literal(command[1]),
                    px + 14 + 132, y, Theme.MUTED);
            y += 12;
        }

        y += 6;
        extractor.fill(px + 14, y, right - 14, y + 1, Theme.withAlpha(Theme.BORDER, 120));
        y += 9;
        extractor.text(this.font, Component.literal("TIPS"), px + 14, y, Theme.FAINT);
        y += 14;
        bullet(extractor, px + 14, y, "Green profit is post-fee and post-undercut.");
        y += 12;
        bullet(extractor, px + 14, y, "Confidence reflects active depth and sold history.");
        y += 12;
        bullet(extractor, px + 14, y, "Every purchase and sale is confirmed by you.");
    }

    private void bullet(GuiGraphicsExtractor extractor, int x, int y, String text) {
        extractor.fill(x, y + 3, x + 3, y + 6, Theme.GREEN);
        extractor.text(this.font, Component.literal(text), x + 9, y, Theme.MUTED);
    }

    @Override
    public void onClose() {
        close();
    }

    private void close() {
        this.minecraft.setScreenAndShow(parent);
    }
}
