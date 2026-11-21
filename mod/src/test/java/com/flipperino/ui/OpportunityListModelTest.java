package com.flipperino.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.flipperino.TestOpportunities;
import com.flipperino.feed.Opportunity;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OpportunityListModelTest {
    private static final Opportunity A = TestOpportunities.make(
            "a", 2_000_000L, 0.10, "high", 4_000_000L, "2026-11-21T14:00:00Z");
    private static final Opportunity B = TestOpportunities.make(
            "b", 1_000_000L, 0.50, "med", 2_000_000L, "2026-11-21T16:00:00Z");
    private static final Opportunity C = TestOpportunities.make(
            "c", 3_000_000L, 0.20, "low", 5_000_000L, "2026-11-21T13:00:00Z");

    @Test
    void sortsByProfitMarginConfidenceAndEnding() {
        List<Opportunity> all = List.of(A, B, C);

        assertEquals(List.of("c", "a", "b"), ids(OpportunityListModel.view(
                all, OpportunityListModel.Sort.PROFIT, false, Set.of())));
        assertEquals(List.of("b", "c", "a"), ids(OpportunityListModel.view(
                all, OpportunityListModel.Sort.MARGIN, false, Set.of())));
        assertEquals(List.of("a", "b", "c"), ids(OpportunityListModel.view(
                all, OpportunityListModel.Sort.CONFIDENCE, false, Set.of())));
        assertEquals(List.of("c", "a", "b"), ids(OpportunityListModel.view(
                all, OpportunityListModel.Sort.ENDING, false, Set.of())));
    }

    @Test
    void filtersToTheWatchlist() {
        List<Opportunity> result = OpportunityListModel.view(
                List.of(A, B, C),
                OpportunityListModel.Sort.PROFIT,
                true,
                Set.of("a", "c"));

        assertEquals(List.of("c", "a"), ids(result));
    }

    private static List<String> ids(List<Opportunity> opportunities) {
        return opportunities.stream().map(Opportunity::auctionId).toList();
    }
}
