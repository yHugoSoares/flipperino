import math
from collections import Counter
from datetime import datetime
from statistics import median

from .fees import CURRENT_FEES, FeeSchedule
from .similarity import similarity
from .types import (
    Comparable,
    ComparableSale,
    Confidence,
    ListingSnapshot,
    ResaleEstimate,
    RiskFlag,
    Valuation,
)

MODEL_VERSION = "valuation-v1"
WINDOW_HOURS = 168
HALF_LIFE_HOURS = 72.0
MIN_SIMILARITY = 0.80
TOP_K_COMPARABLES = 50
STALE_AFTER_HOURS = 48.0
HIGH_EFFECTIVE_SAMPLE = 10.0
MED_EFFECTIVE_SAMPLE = 4.0


def build_valuation(
    listing: ListingSnapshot,
    candidates: list[ComparableSale],
    *,
    as_of: datetime,
    schedule: FeeSchedule = CURRENT_FEES,
    window_hours: int = WINDOW_HOURS,
    half_life_hours: float = HALF_LIFE_HOURS,
    min_similarity: float = MIN_SIMILARITY,
    top_k: int = TOP_K_COMPARABLES,
    market_ceiling: int | None = None,
) -> Valuation:
    selected: list[Comparable] = []
    for sale in candidates:
        if sale.sold_at >= as_of:
            continue
        age_hours = (as_of - sale.sold_at).total_seconds() / 3600.0
        if age_hours < 0 or age_hours > window_hours:
            continue
        score = similarity(listing.features, sale.features)
        if score is None or score < min_similarity:
            continue
        recency = 0.5 ** (age_hours / half_life_hours)
        weight = (score**2) * recency
        selected.append(
            Comparable(
                auction_id=sale.auction_id,
                price=sale.price,
                sold_at=sale.sold_at,
                similarity=score,
                weight=weight,
                age_hours=age_hours,
                exact=sale.feature_hash == listing.feature_hash,
                buyer_uuid=sale.buyer_uuid,
                seller_uuid=sale.seller_uuid,
            )
        )

    selected.sort(key=lambda comp: (comp.similarity, comp.sold_at), reverse=True)
    selected = selected[:top_k]

    if not selected:
        return _without_estimate(
            listing,
            as_of=as_of,
            schedule=schedule,
            window_hours=window_hours,
            half_life_hours=half_life_hours,
            min_similarity=min_similarity,
            market_ceiling=market_ceiling,
        )

    prices = [comp.price for comp in selected]
    weights = [comp.weight for comp in selected]
    low = _weighted_quantile(prices, weights, 0.25)
    middle = _weighted_quantile(prices, weights, 0.50)
    high = _weighted_quantile(prices, weights, 0.75)
    if market_ceiling is not None and market_ceiling > 0:
        low = min(low, market_ceiling)
        middle = min(middle, market_ceiling)
        high = min(high, market_ceiling)

    total_weight = sum(weights)
    squared_weight = sum(weight * weight for weight in weights)
    effective_sample = (total_weight**2) / squared_weight if squared_weight > 0 else 0.0
    average_similarity = (
        sum(comp.similarity * comp.weight for comp in selected) / total_weight
        if total_weight > 0
        else 0.0
    )
    newest = max(comp.sold_at for comp in selected)
    newest_age_hours = (as_of - newest).total_seconds() / 3600.0
    relative_iqr = (high - low) / middle if middle > 0 else math.inf
    exact_count = sum(1 for comp in selected if comp.exact)

    confidence, confidence_reason = _assess_confidence(
        effective_sample=effective_sample,
        newest_age_hours=newest_age_hours,
        relative_iqr=relative_iqr,
        average_similarity=average_similarity,
    )
    flags, flag_reasons = _assess_risks(
        selected=selected,
        effective_sample=effective_sample,
        newest_age_hours=newest_age_hours,
        average_similarity=average_similarity,
        exact_count=exact_count,
    )

    fees = schedule.breakdown(middle)
    net_low = schedule.breakdown(low).net - listing.buy_price
    net_median = fees.net - listing.buy_price
    net_high = schedule.breakdown(high).net - listing.buy_price
    margin = net_median / listing.buy_price if listing.buy_price > 0 else None
    hold_hours = _expected_hold_hours(selected)

    estimate = ResaleEstimate(
        low=low,
        median=middle,
        high=high,
        comparable_count=len(selected),
        exact_count=exact_count,
        effective_sample_size=effective_sample,
        average_similarity=average_similarity,
        newest_comparable_at=newest,
        comparables=tuple(selected),
    )

    reasoning = [
        f"{len(selected)} comparable BIN sales in the last {window_hours}h "
        f"({exact_count} exact, average similarity {average_similarity:.2f})",
        f"Recency-weighted resale: {_coins(low)} / {_coins(middle)} / {_coins(high)} "
        "coins (p25/median/p75)",
        *(
            [f"Active market ceiling: {_coins(market_ceiling)} coins (next identical BIN)"]
            if market_ceiling is not None
            else []
        ),
        f"Fees at median: {_coins(fees.listing)} listing + {_coins(fees.collection)} "
        f"collection = {_coins(fees.total)}",
        f"Net profit at median: {_coins(net_median)} coins"
        + (f" ({margin:.1%} margin)" if margin is not None else ""),
        f"Confidence {confidence.value}: {confidence_reason}",
        "Risk flags: " + (", ".join(flag.value for flag in flags) if flags else "none"),
        _fee_schedule_reason(schedule),
    ]
    reasoning.extend(flag_reasons)

    return Valuation(
        auction_id=listing.auction_id,
        item_id=listing.features.item_id,
        feature_hash=listing.feature_hash,
        buy_price=listing.buy_price,
        as_of=as_of,
        estimate=estimate,
        fees=fees,
        net_profit_low=net_low,
        net_profit_median=net_median,
        net_profit_high=net_high,
        margin=margin,
        confidence=confidence,
        risk_flags=flags,
        expected_hold_hours=hold_hours,
        reasoning=tuple(reasoning),
        model_version=MODEL_VERSION,
        window_hours=window_hours,
        half_life_hours=half_life_hours,
        min_similarity=min_similarity,
        fee_schedule_effective_from=schedule.effective_from,
        fees_in_game_verified=schedule.in_game_verified,
        market_ceiling=market_ceiling,
    )


def _without_estimate(
    listing: ListingSnapshot,
    *,
    as_of: datetime,
    schedule: FeeSchedule,
    window_hours: int,
    half_life_hours: float,
    min_similarity: float,
    market_ceiling: int | None = None,
) -> Valuation:
    return Valuation(
        auction_id=listing.auction_id,
        item_id=listing.features.item_id,
        feature_hash=listing.feature_hash,
        buy_price=listing.buy_price,
        as_of=as_of,
        estimate=None,
        fees=None,
        net_profit_low=None,
        net_profit_median=None,
        net_profit_high=None,
        margin=None,
        confidence=Confidence.LOW,
        risk_flags=(RiskFlag.LOW_VOLUME, RiskFlag.WEAK_COMPARABLES),
        expected_hold_hours=72.0,
        reasoning=(
            f"No comparable BIN sales in the last {window_hours}h "
            f"(similarity >= {min_similarity:.2f}).",
            _fee_schedule_reason(schedule),
        ),
        model_version=MODEL_VERSION,
        window_hours=window_hours,
        half_life_hours=half_life_hours,
        min_similarity=min_similarity,
        fee_schedule_effective_from=schedule.effective_from,
        fees_in_game_verified=schedule.in_game_verified,
        market_ceiling=market_ceiling,
    )


def _weighted_quantile(values: list[int], weights: list[float], quantile: float) -> int:
    pairs = sorted(zip(values, weights, strict=True), key=lambda pair: pair[0])
    total = sum(weight for _, weight in pairs)
    if total <= 0:
        return pairs[0][0]
    if quantile <= 0:
        return pairs[0][0]
    if quantile >= 1:
        return pairs[-1][0]

    threshold = quantile * total
    cumulative = 0.0
    for value, weight in pairs:
        cumulative += weight
        if cumulative >= threshold:
            return value
    return pairs[-1][0]


def _assess_confidence(
    *,
    effective_sample: float,
    newest_age_hours: float,
    relative_iqr: float,
    average_similarity: float,
) -> tuple[Confidence, str]:
    reason = (
        f"effective sample {effective_sample:.1f}, newest {newest_age_hours:.1f}h, "
        f"relative IQR {relative_iqr:.2f}, average similarity {average_similarity:.2f}"
    )
    if (
        effective_sample >= HIGH_EFFECTIVE_SAMPLE
        and newest_age_hours <= 24
        and relative_iqr <= 0.20
        and average_similarity >= 0.95
    ):
        return Confidence.HIGH, reason
    if (
        effective_sample >= MED_EFFECTIVE_SAMPLE
        and newest_age_hours <= 72
        and relative_iqr <= 0.40
    ):
        return Confidence.MED, reason
    return Confidence.LOW, reason


def _assess_risks(
    *,
    selected: list[Comparable],
    effective_sample: float,
    newest_age_hours: float,
    average_similarity: float,
    exact_count: int,
) -> tuple[tuple[RiskFlag, ...], list[str]]:
    flags: list[RiskFlag] = []
    reasons: list[str] = []

    if len(selected) < 3 or effective_sample < MED_EFFECTIVE_SAMPLE:
        flags.append(RiskFlag.LOW_VOLUME)
        reasons.append(
            f"Low volume: {len(selected)} comps, effective sample {effective_sample:.1f}."
        )

    if newest_age_hours > STALE_AFTER_HOURS:
        flags.append(RiskFlag.STALE_DATA)
        reasons.append(f"Stale data: newest comparable is {newest_age_hours:.1f}h old.")

    if exact_count < 3 or average_similarity < 0.95:
        flags.append(RiskFlag.WEAK_COMPARABLES)
        reasons.append(
            f"Weak comparables: {exact_count} exact, average similarity "
            f"{average_similarity:.2f}."
        )

    latest = max(selected, key=lambda comp: comp.sold_at)
    prices = [comp.price for comp in selected]
    median_price_all = int(median(prices))
    deviations = [abs(price - median_price_all) for price in prices]
    mad = int(median(deviations))
    if len(selected) >= 3:
        if mad > 0 and abs(latest.price - median_price_all) > 3 * mad:
            flags.append(RiskFlag.PRICE_SPIKE)
            reasons.append(
                f"Price spike: latest sale {_coins(latest.price)} vs median "
                f"{_coins(median_price_all)} (MAD {_coins(mad)})."
            )
        elif mad == 0 and abs(latest.price - median_price_all) > 0.10 * median_price_all:
            flags.append(RiskFlag.PRICE_SPIKE)
            reasons.append(
                f"Price spike: latest sale {_coins(latest.price)} deviates from a flat "
                f"{_coins(median_price_all)} market."
            )

    buyer_counts = Counter(comp.buyer_uuid for comp in selected if comp.buyer_uuid)
    pair_counts = Counter(
        (comp.seller_uuid, comp.buyer_uuid)
        for comp in selected
        if comp.seller_uuid and comp.buyer_uuid
    )
    if buyer_counts and max(buyer_counts.values()) >= 3:
        flags.append(RiskFlag.MANIPULATION)
        reasons.append("Manipulation: one buyer appears in 3+ comparable sales.")
    elif pair_counts and max(pair_counts.values()) >= 2:
        flags.append(RiskFlag.MANIPULATION)
        reasons.append("Manipulation: the same seller-buyer pair repeats.")

    ordered = tuple(dict.fromkeys(flags))
    return ordered, reasons


def _expected_hold_hours(selected: list[Comparable]) -> float:
    times = sorted({comp.sold_at for comp in selected})
    if len(times) < 2:
        return 72.0
    intervals = [
        (later - earlier).total_seconds() / 3600.0
        for earlier, later in zip(times[:-1], times[1:], strict=True)
        if later > earlier
    ]
    if not intervals:
        return 72.0
    return float(min(168.0, max(1.0, median(intervals))))


def _coins(amount: int) -> str:
    return f"{amount:,}"


def _fee_schedule_reason(schedule: FeeSchedule) -> str:
    verification = "in-game verified" if schedule.in_game_verified else "docs-only, not in-game"
    return f"Fee schedule {schedule.effective_from.isoformat()} ({verification})."
