package com.flipperino.ui;

import com.flipperino.config.FlipFilters;
import com.flipperino.config.FlipperinoConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Tabbed settings: General, Filters, Alerts and Display. */
public final class ConfigScreen extends Screen {
    private static final int BOX_HEIGHT = 18;
    private static final int STEP = 38;
    private static final int SIDEBAR = 110;

    private enum Section {
        GENERAL("flipperino.settings.general"),
        FILTERS("flipperino.settings.filters"),
        ALERTS("flipperino.settings.alerts"),
        DISPLAY("flipperino.settings.display");

        private final String key;

        Section(String key) {
            this.key = key;
        }
    }

    private final UiContext context;
    private FlipperinoConfig draft;
    private FlipFilters filterDraft;
    private Section section = Section.GENERAL;

    private EditBox scanInterval;
    private EditBox minProfit;
    private EditBox minMargin;
    private EditBox maxPrice;
    private EditBox purse;
    private EditBox minVolume;
    private EditBox extraFields;
    private EditBox backendUrl;
    private EditBox cooldown;
    private EditBox maxAlerts;
    private EditBox toastSeconds;
    private EditBox hudX;
    private EditBox hudY;

    private FlatButton confidence;
    private FlatButton chatMode;
    private FlatButton alerts;
    private FlatButton autoJournal;
    private FlatButton toast;
    private FlatButton chat;
    private FlatButton sound;
    private FlatButton dnd;
    private FlatButton hud;
    private FlatButton colorblind;
    private FlatButton scale;
    private FlatButton pet;
    private FlatButton weapon;
    private FlatButton drill;
    private FlatButton mining;
    private FlatButton forageTool;
    private FlatButton forageArmor;
    private FlatButton fishing;
    private FlatButton accessory;

    private String error;
    private boolean draggingHud;
    private int previewX;
    private int previewY;
    private int previewWidth;

    public ConfigScreen(UiContext context) {
        super(Component.translatable("flipperino.screen.settings"));
        this.context = context;
        this.draft = context.configs().get().copy().normalize();
        this.filterDraft = context.filters().get().copy().normalize();
    }

    private int panelWidth() {
        return Math.min(this.width - 24, 620);
    }

    private int panelX() {
        return (this.width - panelWidth()) / 2;
    }

    private int panelY() {
        return Tabs.contentTop() + 2;
    }

    private int panelHeight() {
        return Math.min(this.height - panelY() - 8, 430);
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
        return panelY() + 42 + row * STEP;
    }

    @Override
    protected void init() {
        super.init();
        Tabs.add(this, this.font, context, Tabs.Tab.SETTINGS,
                widget -> this.addRenderableWidget(widget));

        int navX = panelX() + 8;
        int navY = panelY() + 34;
        int navWidth = SIDEBAR - 16;
        for (Section value : Section.values()) {
            boolean active = value == section;
            addRenderableWidget(new FlatButton(
                    navX, navY + value.ordinal() * 22, navWidth, 18,
                    Component.translatable(value.key), this.font,
                    active ? Theme.BTN_BLUE : Theme.BTN,
                    active ? Theme.BLUE : Theme.MUTED,
                    active ? Theme.BLUE : Theme.FAINT,
                    () -> {
                        if (section != value) {
                            try {
                                applyFields();
                            } catch (NumberFormatException ignored) {
                                // Keep the valid draft values; the bad text stays in the box.
                            }
                            section = value;
                        }
                        error = null;
                        rebuildWidgets();
                    }));
        }

        switch (section) {
            case GENERAL -> buildGeneral();
            case FILTERS -> buildFilters();
            case ALERTS -> buildAlerts();
            case DISPLAY -> buildDisplay();
        }

        int buttonY = panelY() + panelHeight() - 26;
        int buttonWidth = Math.max(64, Math.min(104, (contentWidth() - 12) / 3));
        int buttonLeft = contentX() + (contentWidth() - (buttonWidth * 3 + 12)) / 2;
        addRenderableWidget(new FlatButton(buttonLeft, buttonY, buttonWidth, 18,
                Component.translatable("flipperino.button.save"), this.font,
                Theme.BTN_GREEN, Theme.GREEN, Theme.GREEN, this::save));
        addRenderableWidget(new FlatButton(buttonLeft + buttonWidth + 6, buttonY,
                buttonWidth, 18, Component.translatable("flipperino.button.cancel"),
                this.font, Theme.BTN, Theme.MUTED, Theme.FAINT, this::close));
        addRenderableWidget(new FlatButton(buttonLeft + (buttonWidth + 6) * 2, buttonY,
                buttonWidth, 18, Component.translatable("flipperino.button.reset"),
                this.font, Theme.BTN_RED, Theme.RED, Theme.RED,
                () -> {
                    draft = FlipperinoConfig.defaults();
                    filterDraft = FlipFilters.defaults();
                    error = null;
                    rebuildWidgets();
                }));
    }

    private void buildGeneral() {
        scanInterval = textBox(fieldX(0), fieldY(0), columnWidth(),
                Integer.toString(draft.scanIntervalSeconds), 5);
        maxPrice = textBox(fieldX(1), fieldY(0), columnWidth(),
                Long.toString(filterDraft.maxCost), 18);
        minProfit = textBox(fieldX(0), fieldY(1), columnWidth(),
                Long.toString(filterDraft.minProfit), 18);
        purse = textBox(fieldX(1), fieldY(1), columnWidth(),
                Long.toString(draft.purse), 18);
        backendUrl = textBox(contentX(), fieldY(2), contentWidth(),
                draft.serverUrl, 200);
        autoJournal = toggle(contentX(), fieldY(3), columnWidth(),
                () -> draft.autoJournal, value -> draft.autoJournal = value,
                "flipperino.settings.auto_journal");
    }

    private void buildFilters() {
        confidence = addRenderableWidget(new FlatButton(
                fieldX(0), fieldY(0), columnWidth(), BOX_HEIGHT,
                Component.translatable("flipperino.settings.confidence",
                        Component.translatable(confidenceKey(draft.minConfidence))),
                this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE,
                () -> {
                    draft.minConfidence = nextConfidence(draft.minConfidence);
                    confidence.setMessage(Component.translatable(
                            "flipperino.settings.confidence",
                            Component.translatable(confidenceKey(draft.minConfidence))));
                }));
        minMargin = textBox(fieldX(1), fieldY(0), columnWidth(),
                Double.toString(filterDraft.minProfitPercent), 10);
        minVolume = textBox(fieldX(0), fieldY(1), columnWidth(),
                Integer.toString(filterDraft.minVolume), 6);
        extraFields = textBox(fieldX(1), fieldY(1), columnWidth(),
                Integer.toString(filterDraft.visibility.extraFields), 2);

        int gap = 6;
        int width = (contentWidth() - gap * 2) / 3;
        int row = fieldY(2);
        pet = category(contentX(), row, width, "PET", "flipperino.category.pet");
        weapon = category(contentX() + width + gap, row, width,
                "DUNGEON_WEAPON", "flipperino.category.dungeon");
        drill = category(contentX() + (width + gap) * 2, row, width,
                "DRILL", "flipperino.category.drill");
        mining = category(contentX(), row + 22, width, "MINING_ARMOR",
                "flipperino.category.mining");
        forageTool = category(contentX() + width + gap, row + 22, width,
                "FORAGING_TOOL", "flipperino.category.foraging");
        forageArmor = category(contentX() + (width + gap) * 2, row + 22, width,
                "FORAGING_ARMOR", "flipperino.category.foraging_armor");
        fishing = category(contentX(), row + 44, width, "FISHING",
                "flipperino.category.fishing");
        accessory = category(contentX() + width + gap, row + 44, width,
                "ACCESSORY", "flipperino.category.accessory");
    }

    private void buildAlerts() {
        cooldown = textBox(fieldX(0), fieldY(0), columnWidth(),
                Integer.toString(draft.alertCooldownSeconds), 6);
        maxAlerts = textBox(fieldX(1), fieldY(0), columnWidth(),
                Integer.toString(draft.maxAlertsPerMinute), 4);
        toastSeconds = textBox(fieldX(0), fieldY(1), columnWidth(),
                Integer.toString(draft.toastSeconds), 3);
        chatMode = addRenderableWidget(new FlatButton(
                fieldX(1), fieldY(1), columnWidth(), BOX_HEIGHT,
                chatModeLabel(),
                this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE,
                () -> {
                    draft.chatDetail = nextChatDetail(draft.chatDetail);
                    chatMode.setMessage(chatModeLabel());
                }));

        int gap = 6;
        int width = (contentWidth() - gap * 3) / 4;
        int row = fieldY(2);
        toast = toggle(contentX(), row, width,
                () -> draft.toastEnabled, value -> draft.toastEnabled = value,
                "flipperino.settings.toast");
        chat = toggle(contentX() + width + gap, row, width,
                () -> draft.chatAlerts, value -> draft.chatAlerts = value,
                "flipperino.settings.chat");
        sound = toggle(contentX() + (width + gap) * 2, row, width,
                () -> draft.alertSound, value -> draft.alertSound = value,
                "flipperino.settings.sound");
        dnd = toggle(contentX() + (width + gap) * 3, row, width,
                () -> draft.doNotDisturb, value -> draft.doNotDisturb = value,
                "flipperino.settings.dnd");
        alerts = toggle(contentX(), row + 24, width,
                () -> draft.alertsEnabled, value -> draft.alertsEnabled = value,
                "flipperino.settings.alerts_enabled");
    }

    private void buildDisplay() {
        hud = toggle(contentX(), fieldY(0), columnWidth(),
                () -> draft.showHud, value -> draft.showHud = value,
                "flipperino.settings.hud");
        colorblind = toggle(fieldX(1), fieldY(0), columnWidth(),
                () -> draft.colorblind, value -> draft.colorblind = value,
                "flipperino.settings.colorblind");
        scale = addRenderableWidget(new FlatButton(
                contentX(), fieldY(1), columnWidth(), BOX_HEIGHT,
                Component.translatable("flipperino.settings.scale",
                        draft.hudScale + "%"),
                this.font, Theme.BTN_BLUE, Theme.BLUE, Theme.BLUE,
                () -> {
                    draft.hudScale = nextScale(draft.hudScale);
                    scale.setMessage(Component.translatable(
                            "flipperino.settings.scale", draft.hudScale + "%"));
                }));
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            float delta) {
        Theme.setColorblind(draft.colorblind);
        Theme.dim(extractor, this.width, this.height);
        int px = panelX();
        int py = panelY();
        int pw = panelWidth();
        int ph = panelHeight();
        int right = px + pw;
        Theme.panel(extractor, px, py, pw, ph);

        extractor.fill(px + 1, py + 1, right - 1, py + 26, Theme.HEADER);
        extractor.fill(px + 1, py + 25, right - 1, py + 26, Theme.GOLD);
        extractor.text(this.font, Component.translatable("flipperino.screen.settings"),
                px + 10, py + 7, Theme.GOLD);
        extractor.text(this.font, Component.translatable("flipperino.settings.apply"),
                px + 82, py + 8, Theme.FAINT);

        extractor.fill(px + 1, py + 26, px + SIDEBAR, py + ph - 1, Theme.PANEL_ALT);
        extractor.fill(px + SIDEBAR - 1, py + 26, px + SIDEBAR, py + ph - 1, Theme.BORDER);

        super.extractRenderState(extractor, mouseX, mouseY, delta);
        switch (section) {
            case GENERAL -> {
                label(extractor, 0, 0, "flipperino.settings.scan_interval");
                label(extractor, 1, 0, "flipperino.settings.max_price");
                label(extractor, 0, 1, "flipperino.settings.min_profit");
                label(extractor, 1, 1, "flipperino.settings.purse");
                label(extractor, 0, 2, "flipperino.settings.backend_url");
                label(extractor, 0, 3, "flipperino.settings.auto_journal");
            }
            case FILTERS -> {
                label(extractor, 0, 0, "flipperino.settings.min_confidence");
                label(extractor, 1, 0, "flipperino.settings.min_profit_percent");
                label(extractor, 0, 1, "flipperino.settings.min_volume");
                label(extractor, 1, 1, "flipperino.settings.extra_fields");
                extractor.text(this.font, Component.translatable("flipperino.settings.categories"),
                        contentX(), fieldY(2) - 14, Theme.FAINT);
            }
            case ALERTS -> {
                label(extractor, 0, 0, "flipperino.settings.cooldown");
                label(extractor, 1, 0, "flipperino.settings.alerts_per_minute");
                label(extractor, 0, 1, "flipperino.settings.toast_seconds");
                label(extractor, 1, 1, "flipperino.settings.chat_mode");
                extractor.text(this.font, Component.translatable("flipperino.settings.channels"),
                        contentX(), fieldY(2) - 14, Theme.FAINT);
            }
            case DISPLAY -> {
                drawHudPreview(extractor);
                extractor.text(this.font, Component.translatable("flipperino.settings.drag_hud"),
                        previewX, previewY + 46, Theme.FAINT);
            }
        }

        if (error != null) {
            extractor.centeredText(this.font, Component.literal(error),
                    contentX() + contentWidth() / 2, py + ph - 42, Theme.RED);
        }
    }

    private void drawHudPreview(GuiGraphicsExtractor extractor) {
        int y = fieldY(2) + 6;
        previewX = contentX();
        previewWidth = contentWidth();
        previewY = y;
        extractor.fill(previewX, y, previewX + previewWidth, y + 40, Theme.HEADER);
        Theme.border(extractor, previewX, y, previewWidth, 40, Theme.BORDER);

        int boxWidth = 70;
        int boxX = previewX + previewWidth - 4 - draft.hudX - boxWidth;
        int boxY = y + 4 + Math.min(draft.hudY, 24);
        extractor.fill(boxX, boxY, boxX + boxWidth, boxY + 14, Theme.BTN_GOLD);
        Theme.border(extractor, boxX, boxY, boxWidth, 14, Theme.GOLD);
        extractor.centeredText(this.font,
                Component.translatable("flipperino.settings.hud_sample"),
                boxX + boxWidth / 2, boxY + 3, Theme.GOLD);
    }

    private void label(GuiGraphicsExtractor extractor, int column, int row, String key) {
        extractor.text(this.font, Component.translatable(key),
                fieldX(column) + 2, fieldY(row) - 14, Theme.FAINT);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (section == Section.DISPLAY) {
            int boxWidth = 70;
            int boxX = previewX + previewWidth - 4 - draft.hudX - boxWidth;
            int boxY = previewY + 4 + Math.min(draft.hudY, 24);
            if (event.x() >= boxX && event.x() <= boxX + boxWidth
                    && event.y() >= boxY && event.y() <= boxY + 14) {
                draggingHud = true;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (super.mouseDragged(event, dragX, dragY)) {
            return true;
        }
        if (draggingHud) {
            int boxWidth = 70;
            draft.hudX = Math.max(0, Math.min(previewWidth - boxWidth - 4,
                    previewX + previewWidth - 4 - boxWidth - (int) event.x()));
            draft.hudY = Math.max(0, Math.min(24, (int) event.y() - previewY - 4));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingHud) {
            draggingHud = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        close();
    }

    private void close() {
        this.minecraft.setScreenAndShow(null);
    }

    private void save() {
        try {
            applyFields();
            filterDraft.normalize();
            draft.minProfit = filterDraft.minProfit;
            draft.minMargin = filterDraft.minMarginFraction();
            draft.maxPrice = filterDraft.maxCost;
            draft.whitelist = new java.util.ArrayList<>(filterDraft.whitelist);
            draft.blacklist = new java.util.ArrayList<>(filterDraft.blacklist);
            draft.normalize();
            context.configs().replace(draft);
            context.filters().replace(filterDraft);
            context.feed().refreshNow();
            Theme.setColorblind(draft.colorblind);
            close();
        } catch (NumberFormatException exception) {
            error = Component.translatable("flipperino.settings.invalid").getString();
        }
    }

    private void applyFields() {
        if (scanInterval != null) {
            draft.scanIntervalSeconds = Integer.parseInt(scanInterval.getValue().trim());
        }
        if (minProfit != null) {
            filterDraft.minProfit = Long.parseLong(minProfit.getValue().trim());
        }
        if (maxPrice != null) {
            filterDraft.maxCost = Long.parseLong(maxPrice.getValue().trim());
        }
        if (minMargin != null) {
            filterDraft.minProfitPercent = Double.parseDouble(minMargin.getValue().trim());
        }
        if (minVolume != null) {
            filterDraft.minVolume = Integer.parseInt(minVolume.getValue().trim());
        }
        if (extraFields != null) {
            filterDraft.visibility.extraFields = Integer.parseInt(extraFields.getValue().trim());
        }
        if (purse != null) {
            draft.purse = Long.parseLong(purse.getValue().trim());
        }
        if (backendUrl != null) {
            draft.serverUrl = backendUrl.getValue().trim();
        }
        if (cooldown != null) {
            draft.alertCooldownSeconds = Integer.parseInt(cooldown.getValue().trim());
        }
        if (maxAlerts != null) {
            draft.maxAlertsPerMinute = Integer.parseInt(maxAlerts.getValue().trim());
        }
        if (toastSeconds != null) {
            draft.toastSeconds = Integer.parseInt(toastSeconds.getValue().trim());
        }
    }

    private EditBox textBox(int x, int y, int width, String value, int maxLength) {
        EditBox box = new EditBox(this.font, x, y, width, BOX_HEIGHT, Component.empty());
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
            String key) {
        FlatButton[] holder = new FlatButton[1];
        holder[0] = addRenderableWidget(new FlatButton(
                x, y, width, BOX_HEIGHT, toggleLabel(key, getter.getAsBoolean()),
                this.font, Theme.BTN, Theme.MUTED, Theme.FAINT,
                () -> {
                    setter.accept(!getter.getAsBoolean());
                    holder[0].setMessage(toggleLabel(key, getter.getAsBoolean()));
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

    private FlatButton category(int x, int y, int width, String value, String labelKey) {
        FlatButton[] holder = new FlatButton[1];
        holder[0] = addRenderableWidget(new FlatButton(
                x, y, width, BOX_HEIGHT, Component.translatable(labelKey),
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

    private static Component toggleLabel(String key, boolean enabled) {
        return Component.translatable(key).append(" ").append(
                Component.translatable(enabled
                        ? "flipperino.settings.on"
                        : "flipperino.settings.off"));
    }

    private static String confidenceKey(String value) {
        return switch (value) {
            case "high" -> "flipperino.confidence.high";
            case "low" -> "flipperino.confidence.low";
            default -> "flipperino.confidence.med";
        };
    }

    private Component chatModeLabel() {
        return Component.translatable("flipperino.settings.chat_mode_value",
                Component.translatable("flipperino.chat.detail." + draft.chatDetail));
    }

    private static String nextChatDetail(String value) {
        return switch (value) {
            case "simplified" -> "normal";
            case "normal" -> "detailed";
            default -> "simplified";
        };
    }

    private static int nextScale(int current) {
        return switch (current) {
            case 75 -> 100;
            case 100 -> 125;
            case 125 -> 150;
            default -> 75;
        };
    }

    private static String nextConfidence(String value) {
        return switch (value) {
            case "low" -> "med";
            case "med" -> "high";
            default -> "low";
        };
    }
}
