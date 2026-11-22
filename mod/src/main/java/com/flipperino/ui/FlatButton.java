package com.flipperino.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** A flat, color-coded button with a hover highlight and no vanilla texture. */
public final class FlatButton extends AbstractButton {
    private final Font font;
    private final Runnable action;
    private int background;
    private int textColor;
    private int accent;
    private boolean underline;

    public FlatButton(
            int x,
            int y,
            int width,
            int height,
            Component message,
            Font font,
            int background,
            int textColor,
            Runnable action) {
        this(x, y, width, height, message, font, background, textColor, 0, action);
    }

    public FlatButton(
            int x,
            int y,
            int width,
            int height,
            Component message,
            Font font,
            int background,
            int textColor,
            int accent,
            Runnable action) {
        super(x, y, width, height, message);
        this.font = font;
        this.background = background;
        this.textColor = textColor;
        this.accent = accent;
        this.action = action;
    }

    public FlatButton setUnderline(boolean underline) {
        this.underline = underline;
        return this;
    }

    public FlatButton setPalette(int background, int textColor, int accent) {
        this.background = background;
        this.textColor = textColor;
        this.accent = accent;
        return this;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        action.run();
    }

    @Override
    protected void extractContents(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            float delta) {
        boolean hovered = active && isHovered();
        int fill = active
                ? (hovered ? Theme.lighten(background, 0.14f) : background)
                : Theme.withAlpha(background, 130);
        extractor.fill(getX(), getY(), getX() + this.width, getY() + this.height, fill);
        Theme.border(
                extractor,
                getX(),
                getY(),
                this.width,
                this.height,
                hovered ? Theme.BORDER_LIGHT : Theme.BORDER);
        if (accent != 0) {
            extractor.fill(
                    getX() + 2,
                    getY() + 3,
                    getX() + 5,
                    getY() + this.height - 3,
                    active ? accent : Theme.withAlpha(accent, 120));
        }
        if (underline) {
            extractor.fill(getX(), getY() + this.height - 2,
                    getX() + this.width, getY() + this.height, accent);
        }
        int color = active ? textColor : Theme.FAINT;
        extractor.centeredText(
                font,
                getMessage(),
                getX() + this.width / 2,
                getY() + (this.height - 8) / 2,
                color);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
