package com.flipperino.market;

import com.flipperino.rest.RestClient;
import com.flipperino.rest.ValuationExplanation;
import java.util.function.Consumer;

/** Screen-facing valuation lookup, implemented by local and backend modes. */
public interface ExplanationProvider {
    void fetchExplanation(
            String auctionId,
            Consumer<RestClient.Result<ValuationExplanation>> callback);
}
