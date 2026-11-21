package com.flipperino.ui;

import com.flipperino.config.ConfigManager;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.market.FeedControl;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Settings screen. Works on a draft so Cancel discards edits. */
public final class ConfigScreen extends Screen {
    private static final int BOX_HEIGHT = 18;

    private final Screen parent;
    private final ConfigManager configs;
    private final FeedControl feed;
    private FlipperinoConfig draft;

    private EditBox scanInterval;
    private EditBox minProfit;
    private EditBox minMargin;
    private EditBox maxPrice;
    private EditBox purse;
    private EditBox cooldown;
    private EditBox maxAlerts;
    private EditBox hudX;
    private EditBox hudY;

    private Button confidence;
    private Button alerts;
    private Button sound;
    private Button dnd;
    private Button hud;
    private Button pet;
    private Button weapon;
    private Button armor;

    private String error;

    public ConfigScreen(
            Screen parent,
            ConfigManager configs,
            FeedControl feed) {
        super(Component.literal("Flipperino settings"));
        this.parent = parent;
        this.configs = configs;
        this.feed = feed;
        this.draft = configs.get().copy().normalize();
    }

    @Override
    protected void init() {
        super.init();
        int contentWidth = Math.min(this.width - 20, 440);
        int left = (this.width - contentWidth) / 2;
        int column = (contentWidth - 10) / 2;
        int right = left + column + 10;

        scanInterval = textBox(left, 36, contentWidth, Integer.toString(draft.scanIntervalSeconds), 5);
        int labelWidth = 92;
        int fieldWidth = column - labelWidth;
        minProfit = textBox(left + labelWidth, 60, fieldWidth, Long.toString(draft.minProfit), 18);
        maxPrice = textBox(right + labelWidth, 60, fieldWidth, Long.toString(draft.maxPrice), 18);
        minMargin = textBox(left + labelWidth, 84, fieldWidth, Double.toString(draft.minMargin), 10);
        purse = textBox(right + labelWidth, 84, fieldWidth, Long.toString(draft.purse), 18);
        cooldown = textBox(left + labelWidth, 108, fieldWidth,
                Integer.toString(draft.alertCooldownSeconds), 6);
        maxAlerts = textBox(right + labelWidth, 108, fieldWidth,
                Integer.toString(draft.maxAlertsPerMinute), 4);
        hudX = textBox(left + labelWidth, 132, fieldWidth, Integer.toString(draft.hudX), 5);
        hudY = textBox(right + labelWidth, 132, fieldWidth, Integer.toString(draft.hudY), 5);

        int toggleY = 158;
        int toggleGap = 4;
        int toggleWidth = (contentWidth - toggleGap * 4) / 5;
        confidence = addRenderableWidget(Button.builder(
                        Component.literal("Conf: " + draft.minConfidence.toUpperCase()),
                        button -> {
                            draft.minConfidence = nextConfidence(draft.minConfidence);
                            button.setMessage(Component.literal(
                                    "Conf: " + draft.minConfidence.toUpperCase()));
                        })
                .bounds(left, toggleY, toggleWidth, BOX_HEIGHT)
                .build());
        alerts = toggle(left + (toggleWidth + toggleGap), toggleY, toggleWidth,
                () -> draft.alertsEnabled, value -> draft.alertsEnabled = value, "Alerts");
        sound = toggle(left + (toggleWidth + toggleGap) * 2, toggleY, toggleWidth,
                () -> draft.alertSound, value -> draft.alertSound = value, "Sound");
        dnd = toggle(left + (toggleWidth + toggleGap) * 3, toggleY, toggleWidth,
                () -> draft.doNotDisturb, value -> draft.doNotDisturb = value, "DND");
        hud = toggle(left + (toggleWidth + toggleGap) * 4, toggleY, toggleWidth,
                () -> draft.showHud, value -> draft.showHud = value, "HUD");

        int categoryY = 184;
        int categoryGap = 4;
        int categoryWidth = (contentWidth - categoryGap * 2) / 3;
        pet = category(left, categoryY, categoryWidth, "PET", "Pet");
        weapon = category(left + categoryWidth + categoryGap, categoryY, categoryWidth,
                "DUNGEON_WEAPON", "Weapon");
        armor = category(left + (categoryWidth + categoryGap) * 2, categoryY, categoryWidth,
                "DUNGEON_ARMOR", "Armor");

        int buttonY = 210;
        int buttonWidth = Math.max(60, Math.min(100, (contentWidth - 20) / 3));
        int buttonTotal = buttonWidth * 3 + 20;
        int buttonLeft = (this.width - buttonTotal) / 2;
        addRenderableWidget(Button.builder(Component.literal("Save"), button -> save())
                .bounds(buttonLeft, buttonY, buttonWidth, BOX_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> close())
                .bounds(buttonLeft + buttonWidth + 10, buttonY, buttonWidth, BOX_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Reset"), button -> {
                    draft = FlipperinoConfig.defaults();
                    error = null;
                    rebuildWidgets();
                })
                .bounds(buttonLeft + (buttonWidth + 10) * 2, buttonY, buttonWidth, BOX_HEIGHT)
                .build());
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            float delta) {
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        int labelColor = 0xFFAAAAAA;
        int white = 0xFFFFFFFF;

        extractor.centeredText(this.font, this.title, this.width / 2, 6, white);

        int contentWidth = Math.min(this.width - 20, 440);
        int left = (this.width - contentWidth) / 2;
        int column = (contentWidth - 10) / 2;
        int right = left + column + 10;
        int labelWidth = 92;

        extractor.text(this.font, Component.literal("Full scan interval (seconds)"), left, 26, labelColor);
        extractor.text(this.font, Component.literal("Min profit"), left, 65, labelColor);
        extractor.text(this.font, Component.literal("Max price"), right, 65, labelColor);
        extractor.text(this.font, Component.literal("Min margin"), left, 89, labelColor);
        extractor.text(this.font, Component.literal("Purse (0 = no cap)"), right, 89, labelColor);
        extractor.text(this.font, Component.literal("Cooldown (s)"), left, 113, labelColor);
        extractor.text(this.font, Component.literal("Alerts / min"), right, 113, labelColor);
        extractor.text(this.font, Component.literal("HUD X"), left, 137, labelColor);
        extractor.text(this.font, Component.literal("HUD Y"), right, 137, labelColor);

        if (error != null) {
            extractor.centeredText(
                    this.font,
                    Component.literal(error).withStyle(ChatFormatting.RED),
                    this.width / 2,
                    230,
                    0xFFFF5555);
        }
    }

    @Override
    public void onClose() {
        close();
    }

    private void close() {
        this.minecraft.setScreenAndShow(parent);
    }

    private void save() {
        try {
            applyFields();
            draft.normalize();
            configs.replace(draft);
            feed.refreshNow();
            close();
        } catch (NumberFormatException exception) {
            error = "Enter valid numbers";
        }
    }

    private void applyFields() {
        draft.scanIntervalSeconds = Integer.parseInt(scanInterval.getValue().trim());
        draft.minProfit = Long.parseLong(minProfit.getValue().trim());
        draft.maxPrice = Long.parseLong(maxPrice.getValue().trim());
        draft.minMargin = Double.parseDouble(minMargin.getValue().trim());
        draft.purse = Long.parseLong(purse.getValue().trim());
        draft.alertCooldownSeconds = Integer.parseInt(cooldown.getValue().trim());
        draft.maxAlertsPerMinute = Integer.parseInt(maxAlerts.getValue().trim());
        draft.hudX = Integer.parseInt(hudX.getValue().trim());
        draft.hudY = Integer.parseInt(hudY.getValue().trim());
    }

    private EditBox textBox(int x, int y, int width, String value, int maxLength) {
        EditBox box = new EditBox(this.font, x, y, width, BOX_HEIGHT, Component.empty());
        box.setMaxLength(maxLength);
        box.setValue(value);
        addRenderableWidget(box);
        return box;
    }

    private Button toggle(
            int x,
            int y,
            int width,
            java.util.function.BooleanSupplier getter,
            java.util.function.Consumer<Boolean> setter,
            String label) {
        Button button = Button.builder(
                        toggleLabel(label, getter.getAsBoolean()),
                        pressed -> {
                            setter.accept(!getter.getAsBoolean());
                            pressed.setMessage(toggleLabel(label, getter.getAsBoolean()));
                        })
                .bounds(x, y, width, BOX_HEIGHT)
                .build();
        addRenderableWidget(button);
        return button;
    }

    private Button category(int x, int y, int width, String value, String label) {
        Button button = Button.builder(categoryLabel(value, label), pressed -> {
                    if (draft.categories.contains(value)) {
                        draft.categories.remove(value);
                    } else {
                        draft.categories.add(value);
                    }
                    pressed.setMessage(categoryLabel(value, label));
                })
                .bounds(x, y, width, BOX_HEIGHT)
                .build();
        addRenderableWidget(button);
        return button;
    }

    private Component categoryLabel(String value, String label) {
        return Component.literal(label)
                .withStyle(draft.categories.contains(value) ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    private static Component toggleLabel(String label, boolean enabled) {
        return Component.literal(label + ": " + (enabled ? "ON" : "OFF"))
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    private static String nextConfidence(String value) {
        return switch (value) {
            case "low" -> "med";
            case "med" -> "high";
            default -> "low";
        };
    }
}
