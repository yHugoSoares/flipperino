package com.flipperino.feed;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Client-side snapshot store; version lets screens rebuild only when the feed changed. */
public final class OpportunityStore {
    private final Map<String, Opportunity> byId = new LinkedHashMap<>();
    private long version;

    public synchronized void replace(List<Opportunity> opportunities) {
        byId.clear();
        for (Opportunity opportunity : opportunities) {
            if (opportunity != null && opportunity.id() != null) {
                byId.put(opportunity.id(), opportunity);
            }
        }
        version++;
    }

    public synchronized void merge(List<Opportunity> opportunities) {
        for (Opportunity opportunity : opportunities) {
            if (opportunity != null && opportunity.id() != null) {
                byId.put(opportunity.id(), opportunity);
            }
        }
        version++;
    }

    public synchronized void upsert(Opportunity opportunity) {
        if (opportunity == null || opportunity.id() == null) {
            return;
        }
        byId.put(opportunity.id(), opportunity);
        version++;
    }

    public synchronized Opportunity find(String auctionId) {
        for (Opportunity opportunity : byId.values()) {
            if (opportunity.auctionId().equals(auctionId)) {
                return opportunity;
            }
        }
        return null;
    }

    public synchronized List<Opportunity> all() {
        return List.copyOf(byId.values());
    }

    public synchronized long version() {
        return version;
    }

    public synchronized int size() {
        return byId.size();
    }
}
