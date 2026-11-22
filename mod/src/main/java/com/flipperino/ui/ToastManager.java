package com.flipperino.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/** In-memory stack of HUD toasts. The newest is rendered first and the stack is capped at three. */
public final class ToastManager {
    public static final int MAX_TOASTS = 3;

    public record Toast(
            String auctionId,
            AlertViewModel view,
            long createdAtMillis,
            long expiresAtMillis) {
    }

    private final Deque<Toast> toasts = new ArrayDeque<>();

    public synchronized void push(AlertViewModel view, int seconds) {
        if (view == null) {
            return;
        }
        long now = System.currentTimeMillis();
        toasts.removeIf(toast -> Objects.equals(toast.auctionId(), view.auctionId()));
        toasts.addFirst(new Toast(
                view.auctionId(), view, now, now + Math.max(1, seconds) * 1_000L));
        while (toasts.size() > MAX_TOASTS) {
            toasts.removeLast();
        }
    }

    public synchronized List<Toast> active(long nowMillis) {
        toasts.removeIf(toast -> toast.expiresAtMillis() <= nowMillis);
        return List.copyOf(toasts);
    }

    public synchronized void dismiss(String auctionId) {
        toasts.removeIf(toast -> Objects.equals(toast.auctionId(), auctionId));
    }

    public synchronized void clear() {
        toasts.clear();
    }

    public synchronized int size() {
        return toasts.size();
    }
}
