package com.flipperino.journal;

/** Mirror of the backend's dated fee schedule; docs-only verification, same as the server. */
public final class TradeFees {
    public static final String SCHEDULE_DATE = "2026-11-20";
    public static final boolean IN_GAME_VERIFIED = false;

    private TradeFees() {
    }

    public static long binListingFee(long price) {
        if (price <= 0) {
            return 0;
        }
        if (price < 10_000_000L) {
            return price / 100;
        }
        if (price <= 100_000_000L) {
            return price * 2 / 100;
        }
        return price * 25 / 1000;
    }

    public static long collectionTax(long price) {
        if (price <= 1_000_000L) {
            return 0;
        }
        long raw = price / 100;
        long cap = price - 1_000_000L;
        return Math.min(raw, cap);
    }

    public static long net(long price) {
        if (price <= 0) {
            return 0;
        }
        return Math.max(0, price - binListingFee(price) - collectionTax(price));
    }
}
