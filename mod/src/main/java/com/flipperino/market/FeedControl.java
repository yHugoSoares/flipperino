package com.flipperino.market;

import com.flipperino.feed.FeedStatus;

/** Common lifecycle for local and optional backend feed sources. */
public interface FeedControl {
    void start();

    void stop();

    void restart();

    void refreshNow();

    FeedStatus status();

    default boolean isActive(String auctionId) {
        return true;
    }
}
