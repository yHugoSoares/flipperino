from statistics import fmean

from .repository import ValuationRepository
from .service import ValuationService
from .types import (
    Confidence,
    ConfidenceMetrics,
    ListingSnapshot,
    ReplayMetrics,
    ReplayPrediction,
    ReplayResult,
)


class ReplayService:
    """Replay historical BIN sales against the valuation engine.

    A prediction for a sale uses only sales that happened before the target listing was first
    observed, so the harness never sees the future. The realized label is the target sale price.
    """

    def __init__(self, repository: ValuationRepository, valuations: ValuationService) -> None:
        self._repository = repository
        self._valuations = valuations

    async def run(self, *, limit: int = 0, offset: int = 0) -> ReplayResult:
        targets = await self._repository.list_replay_targets(limit=limit, offset=offset)
        predictions: list[ReplayPrediction] = []
        skipped_no_comps = 0

        for target in targets:
            listing = ListingSnapshot(
                auction_id=target.auction_id,
                item_name=target.item_name,
                buy_price=target.buy_price,
                feature_hash=target.feature_hash,
                features=target.features,
                first_seen_at=target.first_seen_at,
                bin=True,
            )
            valuation = await self._valuations.value_listing(
                listing,
                as_of=target.first_seen_at,
                use_market_ceiling=False,
            )
            estimate = valuation.estimate
            if estimate is None:
                skipped_no_comps += 1
                continue

            predictions.append(
                ReplayPrediction(
                    auction_id=target.auction_id,
                    item_name=target.item_name,
                    as_of=target.first_seen_at,
                    sold_at=target.sold_at,
                    buy_price=target.buy_price,
                    realized_price=target.realized_price,
                    predicted_low=estimate.low,
                    predicted_median=estimate.median,
                    predicted_high=estimate.high,
                    comparable_count=estimate.comparable_count,
                    confidence=valuation.confidence,
                    risk_flags=valuation.risk_flags,
                )
            )

        return ReplayResult(
            metrics=summarize(predictions, skipped_no_comps),
            predictions=tuple(predictions),
        )


def summarize(
    predictions: list[ReplayPrediction],
    skipped_no_comps: int,
) -> ReplayMetrics:
    usable = [prediction for prediction in predictions if prediction.predicted_median is not None]
    if not usable:
        return ReplayMetrics(
            evaluated=0,
            skipped_no_comps=skipped_no_comps,
            mae=None,
            mape=None,
            range_coverage=None,
            mean_bias=None,
            by_confidence={},
        )

    errors = [_predicted_median(prediction) - prediction.realized_price for prediction in usable]
    percentage_errors = [
        abs(error) / prediction.realized_price
        for error, prediction in zip(errors, usable, strict=True)
        if prediction.realized_price > 0
    ]
    coverage = [
        1.0
        if prediction.predicted_low is not None
        and prediction.predicted_low
        <= prediction.realized_price
        <= (prediction.predicted_high or 0)
        else 0.0
        for prediction in usable
    ]

    grouped: dict[str, list[ReplayPrediction]] = {}
    for prediction in usable:
        if prediction.confidence is None:
            continue
        grouped.setdefault(prediction.confidence.value, []).append(prediction)

    by_confidence = {
        level: _confidence_metrics(items)
        for level, items in sorted(grouped.items())
    }

    return ReplayMetrics(
        evaluated=len(usable),
        skipped_no_comps=skipped_no_comps,
        mae=fmean(abs(error) for error in errors),
        mape=fmean(percentage_errors) if percentage_errors else None,
        range_coverage=fmean(coverage) if coverage else None,
        mean_bias=fmean(errors),
        by_confidence=by_confidence,
    )


def _confidence_metrics(predictions: list[ReplayPrediction]) -> ConfidenceMetrics:
    usable = [item for item in predictions if item.predicted_median is not None]
    if not usable:
        return ConfidenceMetrics(count=0, mae=0.0, range_coverage=0.0)
    errors = [_predicted_median(item) - item.realized_price for item in usable]
    covered = [
        1.0
        if item.predicted_low is not None
        and item.predicted_low <= item.realized_price <= (item.predicted_high or 0)
        else 0.0
        for item in usable
    ]
    return ConfidenceMetrics(
        count=len(usable),
        mae=fmean(abs(error) for error in errors),
        range_coverage=fmean(covered),
    )


__all__ = ["Confidence", "ReplayService", "summarize"]


def _predicted_median(prediction: ReplayPrediction) -> int:
    if prediction.predicted_median is None:
        raise ValueError("prediction has no median")
    return prediction.predicted_median
