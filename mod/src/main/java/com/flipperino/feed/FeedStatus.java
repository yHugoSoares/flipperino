package com.flipperino.feed;

public enum FeedStatus {
    STOPPED("offline"),
    CONNECTING("connecting"),
    CONNECTED("connected"),
    DISCONNECTED("disconnected"),
    RECONNECTING("reconnecting");

    private final String label;

    FeedStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
