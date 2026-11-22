package com.flipperino.ui;

import com.flipperino.config.ConfigManager;
import com.flipperino.feed.Opportunity;
import com.flipperino.feed.OpportunityStore;
import com.flipperino.journal.JournalEntry;
import com.flipperino.journal.JournalManager;
import com.flipperino.market.LocalMarketFeed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Shared dependencies and tab navigation for every Flipperino screen. */
public record UiContext(
        ConfigManager configs,
        OpportunityStore store,
        WatchlistManager watchlist,
        JournalManager journal,
        LocalMarketFeed feed) {

    public void openFlips() {
        show(new FlipListScreen(this, false));
    }

    public void openWatchlist() {
        show(new FlipListScreen(this, true));
    }

    public void open(Tabs.Tab tab) {
        switch (tab) {
            case FLIPS -> openFlips();
            case WATCHLIST -> openWatchlist();
            case JOURNAL -> openJournal();
            case SETTINGS -> openSettings();
            case STATUS -> openStatus();
        }
    }

    public void openJournal() {
        show(new JournalScreen(this));
    }

    public void openSettings() {
        show(new ConfigScreen(this));
    }

    public void openStatus() {
        show(new StatusScreen(this));
    }

    public void openHelp(Screen parent) {
        show(new HelpScreen(this, parent));
    }

    public void openWhy(Screen parent, Opportunity opportunity) {
        show(new ExplanationScreen(parent, this, opportunity));
    }

    public void openJournalEntry(Screen parent, JournalEntry entry) {
        show(new JournalEntryScreen(parent, this, entry));
    }

    public void show(Screen screen) {
        Minecraft.getInstance().setScreenAndShow(screen);
    }
}
