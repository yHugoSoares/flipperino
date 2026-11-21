package com.flipperino.alert;

import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;

/** UI boundary; the network and policy layers never touch Minecraft classes directly. */
public interface AlertSink {
    void chatAlert(Opportunity opportunity, String text);

    void playPing();

    void statusChanged(FeedStatus status);
}
