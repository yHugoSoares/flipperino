package com.flipperino.ui;

import com.flipperino.config.ConfigManager;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.market.FeedControl;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Sectioned settings menu: General, Filters, Alerts and Display. */
public final class ConfigScreen extends Screen {
    private static final int BOX_HEIGHT = 18;
    private static final int MAX_PANEL = 560;
    private static final int SIDEBAR = 112;
    private static final int STEP = 38;

    private enum Section {
        GENERAL("General"),
        FILTERS("Filters"),
        ALERTS("Alerts"),
        DISPLAY("Display");

        private final String label;

        Section(String label) {
            this.label = label;
        }
    }

    private final Screen parent;
    private final ConfigManager configs;
    private final FeedControl feed;
    private FlipperinoConfig draft;
    private Section section = Section.GENERAL;

    private EditBox scanInterval;
    private EditBox minProfit;
    private EditBox minMargin;
    private EditBox maxPrice;
    private EditBox purse;
    private EditBox cooldown;
    private EditBox maxAlerts;
    private EditBox hudX;
    private EditBox hudY;

    private FlatButton confidence;
    private FlatButton chatDetail;
    private FlatButton alerts;
    private FlatButton sound;
    private FlatButton dnd;
    private FlatButton hud;
    private FlatButton pet;
    private FlatButton weapon;
    private FlatButton drill;
    private FlatButton mining;
    private FlatButton forageTool;
    private FlatButton forageArmor;
    private FlatButton fishing;
    private FlatButton accessory;

    private String error;

    public ConfigScreen(Screen parent, ConfigManager configs, FeedControl feed) {
        super(Component.literal("Settings"));
        this.parent = parent;
        this.configs = configs;
        this.feed = feed;
        this.draft = configs.get().copy().normalize();
    }

    private int panelWidth() {
        return Math.min(this.width - 24, MAX_PANEL);
    }

    private int panelHeight() {
        return Math.min(this.height - 20, 320);
    }

    private int panelX() {
        return (this.width - panelWidth()) / 2;
    }

    private int panelY() {
        return Math.max(10, (this.height - panelHeight()) / 2);
    }

    private int contentX() {
        return panelX() + SIDEBAR + 14;
    }

    private int contentWidth() {
        return panelWidth() - SIDEBAR - 28;
    }

    private int columnWidth() {
        return (contentWidth() - 16) / 2;
    }

    private int fieldX(int column) {
        return contentX() + column * (columnWidth() + 16);
    }

    private int fieldY(int row) {
        return panelY() + 64 + row * STEP;
    }

    @Override
    protected void init() {
        super.init();
        int navX = panelX() + 10;
        int navY = panelY() + 44;
        int navWidth = SIDEBAR - 20;
        for (Section value : Section.values()) {
            boolean active = value == section;
            addRenderableWidget(new FlatButton(
                    navX, navY + value.ordinal() * 24, navWidth, 20,
                    Component.literal(value.label), this.font,
                    active ? Theme.BTN_BLUE : Theme.BTN,
                    active ? Theme.BLUE : Theme.MUTED,
                    active ? Theme.BLUE : Theme.FAINT,
                    () -> {
                        if (section != value) {
                            try {
                                applyFields();
                            } catch (NumberFormatException ignored) {
                                // keep the draft values that are valid; leave bad text in the box
                            }
                            section = value;
                        }
                        error = null;
                        rebuildWidgets();
                    }));
        }

        switch (section) {
            case GENERAL -> {
                scanInterval = textBox(fieldX(0), fieldY(0),
                        Integer.toString(draft.scanIntervalSeconds), 5);
                maxPrice = textBox(fieldX(1), fieldY(0),
                        Long.toString(draft.maxPrice), 18);
                minProfit = textBox(fieldX(0), fieldY(1),
                        Long.toString(draft.minProfit), 18);
                purse = textBox(fieldX(1), fieldY(1), Long.toString(draft.purse), 18);
            }
            case FILTERS -> {
                confidence = addRenderableWidget(new FlatButton(
                        fieldX(0), fieldY(0), columnWidth(), BOX_HEIGHT,
                        Component.literal("Confidence: " + draft.minConfidence.toUpperCase()),
                        this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE,
                        () -> {
                            draft.minConfidence = nextConfidence(draft.minConfidence);
                            confidence.setMessage(Component.literal(
                                    "Confidence: " + draft.minConfidence.toUpperCase()));
                        }));
                minMargin = textBox(fieldX(1), fieldY(0),
                        Double.toString(draft.minMargin), 10);
                minProfit = textBox(fieldX(0), fieldY(1),
                        Long.toString(draft.minProfit), 18);

                int y = fieldY(2);
                int gap = 6;
                int width = (contentWidth() - gap * 2) / 3;
                pet = category(contentX(), y, width, "PET", "Pets");
                weapon = category(contentX() + width + gap, y, width,
                        "DUNGEON_WEAPON", "Dungeon");
                drill = category(contentX() + (width + gap) * 2, y, width,
                        "DRILL", "Drills");
                mining = category(contentX(), y + 22, width, "MINING_ARMOR", "Mining");
                forageTool = category(contentX() + width + gap, y + 22, width,
                        "FORAGING_TOOL", "Foraging");
                forageArmor = category(contentX() + (width + gap) * 2, y + 22, width,
                        "FORAGING_ARMOR", "For. Armor");
                fishing = category(contentX(), y + 44, width, "FISHING", "Fishing");
                accessory = category(contentX() + width + gap, y + 44, width,
                        "ACCESSORY", "Accessories");
            }
            case ALERTS -> {
                chatDetail = addRenderableWidget(new FlatButton(
                        fieldX(0), fieldY(1), columnWidth(), BOX_HEIGHT,
                        Component.literal("Chat: " + capitalize(draft.chatDetail)),
                        this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE,
                        () -> {
                            draft.chatDetail = nextChatDetail(draft.chatDetail);
                            chatDetail.setMessage(Component.literal(
                                    "Chat: " + capitalize(draft.chatDetail)));
                        }));
                cooldown = textBox(fieldX(0), fieldY(0),
                        Integer.toString(draft.alertCooldownSeconds), 6);
                maxAlerts = textBox(fieldX(1), fieldY(0),
                        Integer.toString(draft.maxAlertsPerMinute), 4);
                int gap = 6;
                int width = (contentWidth() - gap * 2) / 3;
                int y = fieldY(2);
                alerts = toggle(contentX(), y, width,
                        () -> draft.alertsEnabled, value -> draft.alertsEnabled = value, "Alerts");
                sound = toggle(contentX() + width + gap, y, width,
                        () -> draft.alertSound, value -> draft.alertSound = value, "Sound");
                dnd = toggle(contentX() + (width + gap) * 2, y, width,
                        () -> draft.doNotDisturb, value -> draft.doNotDisturb = value, "DND");
            }
            case DISPLAY -> {
                hudX = textBox(fieldX(0), fieldY(0), Integer.toString(draft.hudX), 5);
                hudY = textBox(fieldX(1), fieldY(0), Integer.toString(draft.hudY), 5);
                hud = toggle(contentX(), fieldY(2), columnWidth(),
                        () -> draft.showHud, value -> draft.showHud = value, "HUD");
            }
            default -> {
            }
        }

        int buttonY = panelY() + panelHeight() - 26;
        int buttonWidth = Math.max(64, Math.min(104, (contentWidth() - 12) / 3));
        int buttonLeft = contentX() + (contentWidth() - (buttonWidth * 3 + 12)) / 2;
        addRenderableWidget(new FlatButton(buttonLeft, buttonY, buttonWidth, 18,
                Component.literal("Save"), this.font, Theme.BTN_GREEN, Theme.GREEN, Theme.GREEN,
                this::save));
        addRenderableWidget(new FlatButton(buttonLeft + buttonWidth + 6, buttonY, buttonWidth, 18,
                Component.literal("Cancel"), this.font, Theme.BTN, Theme.MUTED, Theme.FAINT,
                this::close));
        addRenderableWidget(new FlatButton(buttonLeft + (buttonWidth + 6) * 2, buttonY,
                buttonWidth, 18, Component.literal("Reset"),
                this.font, Theme.BTN_RED, Theme.RED, Theme.RED,
                () -> {
                    draft = FlipperinoConfig.defaults();
                    error = null;
                    rebuildWidgets();
                }));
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
        extractor.text(this.font, Component.literal("SETTINGS"), px + 12, py + 8, Theme.GOLD);
        extractor.text(this.font, Component.literal("apply on save"),
                px + 82, py + 9, Theme.FAINT);

        extractor.fill(px + 1, py + 28, px + SIDEBAR, py + ph - 1, Theme.PANEL_ALT);
        extractor.fill(px + SIDEBAR - 1, py + 28, px + SIDEBAR, py + ph - 1, Theme.BORDER);

        switch (section) {
            case GENERAL -> {
                label(extractor, 0, 0, "Full scan (seconds)");
                label(extractor, 1, 0, "Max price");
                label(extractor, 0, 1, "Min profit");
                label(extractor, 1, 1, "Purse (0 = no cap)");
                hint(extractor, "Scans the whole auction house on this interval.");
            }
            case FILTERS -> {
                label(extractor, 0, 0, "Min confidence");
                label(extractor, 1, 0, "Min margin (0.10 = 10%)");
                label(extractor, 0, 1, "Min profit");
                text(extractor, contentX(), fieldY(2) - 14, "CATEGORIES");
                hint(extractor, "Filters hide deals; they never change the valuation.");
            }
            case ALERTS -> {
                label(extractor, 0, 0, "Cooldown (seconds)");
                label(extractor, 1, 0, "Alerts / minute");
                label(extractor, 0, 1, "Chat alert style");
                text(extractor, contentX(), fieldY(2) - 14, "TOGGLES");
                hint(extractor, "DND silences chat and sound without stopping scans.");
            }
            case DISPLAY -> {
                label(extractor, 0, 0, "HUD X");
                label(extractor, 1, 0, "HUD Y");
                text(extractor, contentX(), fieldY(2) - 14, "HUD");
                hint(extractor, "HUD shows scanner status and the deal count.");
            }
        }

        if (error != null) {
            extractor.centeredText(this.font, Component.literal(error),
                    contentX() + contentWidth() / 2, py + ph - 42, Theme.RED);
        }
    }

    private void label(GuiGraphicsExtractor extractor, int column, int row, String text) {
        text(extractor, fieldX(column), fieldY(row) - 14, text);
    }

    private void text(GuiGraphicsExtractor extractor, int x, int y, String value) {
        extractor.text(this.font, Component.literal(value), x + 2, y, Theme.FAINT);
    }

    private void hint(GuiGraphicsExtractor extractor, String value) {
        extractor.text(this.font, Component.literal(value),
                contentX(), panelY() + panelHeight() - 46, Theme.FAINT);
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
        if (scanInterval != null) {
            draft.scanIntervalSeconds = Integer.parseInt(scanInterval.getValue().trim());
        }
        if (minProfit != null) {
            draft.minProfit = Long.parseLong(minProfit.getValue().trim());
        }
        if (maxPrice != null) {
            draft.maxPrice = Long.parseLong(maxPrice.getValue().trim());
        }
        if (minMargin != null) {
            draft.minMargin = Double.parseDouble(minMargin.getValue().trim());
        }
        if (purse != null) {
            draft.purse = Long.parseLong(purse.getValue().trim());
        }
        if (cooldown != null) {
            draft.alertCooldownSeconds = Integer.parseInt(cooldown.getValue().trim());
        }
        if (maxAlerts != null) {
            draft.maxAlertsPerMinute = Integer.parseInt(maxAlerts.getValue().trim());
        }
        if (hudX != null) {
            draft.hudX = Integer.parseInt(hudX.getValue().trim());
        }
        if (hudY != null) {
            draft.hudY = Integer.parseInt(hudY.getValue().trim());
        }
    }

    private EditBox textBox(int x, int y, String value, int maxLength) {
        EditBox box = new EditBox(this.font, x, y, columnWidth(), BOX_HEIGHT, Component.empty());
        box.setMaxLength(maxLength);
        box.setValue(value);
        addRenderableWidget(box);
        return box;
    }

    private FlatButton toggle(
            int x,
            int y,
            int width,
            java.util.function.BooleanSupplier getter,
            java.util.function.Consumer<Boolean> setter,
            String label) {
        FlatButton[] holder = new FlatButton[1];
        holder[0] = addRenderableWidget(new FlatButton(
                x, y, width, BOX_HEIGHT, toggleLabel(label, getter.getAsBoolean()),
                this.font, Theme.BTN, Theme.MUTED, Theme.FAINT,
                () -> {
                    setter.accept(!getter.getAsBoolean());
                    holder[0].setMessage(toggleLabel(label, getter.getAsBoolean()));
                    palette(holder[0], getter.getAsBoolean());
                }));
        palette(holder[0], getter.getAsBoolean());
        return holder[0];
    }

    private void palette(FlatButton button, boolean enabled) {
        button.setPalette(
                enabled ? Theme.BTN_GREEN : Theme.BTN,
                enabled ? Theme.GREEN : Theme.MUTED,
                enabled ? Theme.GREEN : Theme.FAINT);
    }

    private FlatButton category(int x, int y, int width, String value, String label) {
        FlatButton[] holder = new FlatButton[1];
        holder[0] = addRenderableWidget(new FlatButton(
                x, y, width, BOX_HEIGHT, Component.literal(label),
                this.font, Theme.BTN, Theme.MUTED, Theme.FAINT,
                () -> {
                    if (draft.categories.contains(value)) {
                        draft.categories.remove(value);
                    } else {
                        draft.categories.add(value);
                    }
                    palette(holder[0], draft.categories.contains(value));
                }));
        palette(holder[0], draft.categories.contains(value));
        return holder[0];
    }

    private static Component toggleLabel(String label, boolean enabled) {
        return Component.literal(label + " " + (enabled ? "ON" : "OFF"));
    }

    private static String nextChatDetail(String value) {
        return switch (value) {
            case "simplified" -> "normal";
            case "normal" -> "detailed";
            default -> "simplified";
        };
    }

    private static String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "Normal";
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static String nextConfidence(String value) {
        return switch (value) {
            case "low" -> "med";
            case "med" -> "high";
            default -> "low";
        };
    }
}
