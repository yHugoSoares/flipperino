package com.flipperino.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** In-game help page, reachable from the menu rail. */
public final class HelpScreen extends Screen {
    private static final int MAX_PANEL = 520;
    private static final String[][] COMMANDS = {
            {"/flipperino", "flipperino.help.cmd.menu"},
            {"/flipperino list", "flipperino.help.cmd.list"},
            {"/flipperino settings", "flipperino.help.cmd.settings"},
            {"/flipperino journal", "flipperino.help.cmd.journal"},
            {"/flipperino why <id>", "flipperino.help.cmd.why"},
            {"/flipperino open <id>", "flipperino.help.cmd.open"},
            {"/flipperino watch <id>", "flipperino.help.cmd.watch"},
            {"/flipperino status", "flipperino.help.cmd.status"},
            {"/flipperino scan", "flipperino.help.cmd.scan"},
            {"/flipperino reload", "flipperino.help.cmd.reload"},
            {"/flipperino filters", "flipperino.help.cmd.filters"},
            {"/flipperino dnd", "flipperino.help.cmd.dnd"},
    };

    private final Screen parent;
    private final UiContext context;

    public HelpScreen(UiContext context, Screen parent) {
        super(Component.translatable("flipperino.screen.help"));
        this.context = context;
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
        Theme.setColorblind(context.configs().get().colorblind);
        int width = Math.max(80, Math.min(120, (panelWidth() - 36) / 2));
        addRenderableWidget(new FlatButton(
                panelX() + (panelWidth() - width) / 2,
                panelY() + panelHeight() - 26,
                width, 18, Component.translatable("flipperino.button.back"),
                this.font, Theme.BTN, Theme.TEXT, Theme.FAINT, this::close));
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            float delta) {
        Theme.dim(extractor, this.width, this.height);
        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int ph = panelHeight();
        int right = px + pw;
        Theme.panel(extractor, px, py, pw, ph);

        extractor.fill(px + 1, py + 1, right - 1, py + 28, Theme.HEADER);
        extractor.fill(px + 1, py + 27, right - 1, py + 28, Theme.GOLD);
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        extractor.text(this.font, Component.translatable("flipperino.screen.help"), px + 12, py + 8, Theme.GOLD);
        extractor.text(this.font, Component.translatable("flipperino.help.display_only"),
                right - 12 - this.font.width(Component.translatable("flipperino.help.display_only")), py + 9,
                Theme.FAINT);

        int y = py + 38;
        extractor.text(this.font, Component.translatable("flipperino.help.commands"), px + 14, y, Theme.FAINT);
        y += 14;
        for (String[] command : COMMANDS) {
            if (y > py + ph - 60) {
                break;
            }
            extractor.text(this.font, Component.literal(command[0]), px + 14, y, Theme.GOLD);
            extractor.text(this.font, Component.translatable(command[1]),
                    px + 14 + 132, y, Theme.MUTED);
            y += 12;
        }

        y += 6;
        extractor.fill(px + 14, y, right - 14, y + 1, Theme.withAlpha(Theme.BORDER, 120));
        y += 9;
        extractor.text(this.font, Component.translatable("flipperino.help.tips"), px + 14, y, Theme.FAINT);
        y += 14;
        bullet(extractor, px + 14, y, Component.translatable("flipperino.help.tip_profit"));
        y += 12;
        bullet(extractor, px + 14, y, Component.translatable("flipperino.help.tip_confidence"));
        y += 12;
        bullet(extractor, px + 14, y, Component.translatable("flipperino.help.tip_manual"));
    }

    private void bullet(GuiGraphicsExtractor extractor, int x, int y, Component text) {
        extractor.fill(x, y + 3, x + 3, y + 6, Theme.GREEN);
        extractor.text(this.font, text, x + 9, y, Theme.MUTED);
    }

    @Override
    public void onClose() {
        close();
    }

    private void close() {
        this.minecraft.setScreenAndShow(parent);
    }
}
