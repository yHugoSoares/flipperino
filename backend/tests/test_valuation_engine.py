from datetime import UTC, datetime, timedelta

from flipperino.normalizer.categories import Category
from flipperino.normalizer.features import ItemFeatures, compute_feature_hash
from flipperino.valuation.engine import build_valuation
from flipperino.valuation.fees import FEES_2026_11
from flipperino.valuation.types import (
    ComparableSale,
    Confidence,
    ListingSnapshot,
    RiskFlag,
)

NOW = datetime(2026, 11, 20, 12, 0, tzinfo=UTC)


def _features(**overrides: object) -> ItemFeatures:
    base = ItemFeatures(
        item_id="HYPERION",
        category=Category.DUNGEON_WEAPON,
        tier="MYTHIC",
        reforge="heroic",
        stars=5,
        enchantments={"sharpness": 5, "ultimate_wise": 5},
        hot_potato_count=10,
        recombobulated=True,
        ability_scrolls=["IMPLOSION_SCROLL", "SHADOW_WARP_SCROLL", "WITHER_SHIELD_SCROLL"],
    )
    return base.model_copy(update=overrides)


def _listing(features: ItemFeatures | None = None, buy_price: int = 4_200_000) -> ListingSnapshot:
    chosen = features or _features()
    return ListingSnapshot(
        auction_id="target",
        item_name="Heroic Hyperion",
        buy_price=buy_price,
        feature_hash=compute_feature_hash(chosen),
        features=chosen,
        first_seen_at=NOW,
        bin=True,
    )


def _comp(
    price: int,
    *,
    minutes_ago: int,
    features: ItemFeatures | None = None,
    buyer: str | None = None,
    seller: str | None = None,
) -> ComparableSale:
    chosen = features or _features()
    return ComparableSale(
        auction_id=f"auction-{price}-{minutes_ago}",
        price=price,
        sold_at=NOW - timedelta(minutes=minutes_ago),
        buyer_uuid=buyer,
        seller_uuid=seller,
        feature_hash=compute_feature_hash(chosen),
        features=chosen,
    )


def test_estimates_range_net_profit_and_high_confidence() -> None:
    prices = [5_000_000 + index * 100_000 for index in range(12)]
    comps = [
        _comp(price, minutes_ago=index + 1, buyer=f"b{index}", seller=f"s{index}")
        for index, price in enumerate(prices)
    ]

    valuation = build_valuation(_listing(), comps, as_of=NOW)

    assert valuation.estimate is not None
    estimate = valuation.estimate
    assert estimate.low <= estimate.median <= estimate.high
    assert estimate.comparable_count == 12
    assert estimate.exact_count == 12
    assert valuation.confidence is Confidence.HIGH
    assert valuation.risk_flags == ()

    assert valuation.fees is not None
    assert valuation.fees == FEES_2026_11.breakdown(estimate.median)
    assert valuation.net_profit_median == valuation.fees.net - 4_200_000
    assert valuation.margin is not None and valuation.margin > 0
    assert 1.0 <= valuation.expected_hold_hours <= 168.0
    assert any("Fee schedule" in line for line in valuation.reasoning)


def test_no_comparables_returns_no_estimate() -> None:
    valuation = build_valuation(_listing(), [], as_of=NOW)

    assert valuation.estimate is None
    assert valuation.fees is None
    assert valuation.net_profit_median is None
    assert valuation.confidence is Confidence.LOW
    assert RiskFlag.LOW_VOLUME in valuation.risk_flags
    assert RiskFlag.WEAK_COMPARABLES in valuation.risk_flags


def test_single_comparable_is_low_confidence() -> None:
    valuation = build_valuation(_listing(), [_comp(5_000_000, minutes_ago=30)], as_of=NOW)

    assert valuation.estimate is not None
    assert valuation.confidence is Confidence.LOW
    assert RiskFlag.LOW_VOLUME in valuation.risk_flags
    assert RiskFlag.WEAK_COMPARABLES in valuation.risk_flags


def test_stale_comparables_are_flagged() -> None:
    comps = [_comp(5_000_000 + index * 10_000, minutes_ago=6000 + index) for index in range(4)]
    valuation = build_valuation(_listing(), comps, as_of=NOW)

    assert RiskFlag.STALE_DATA in valuation.risk_flags
    assert valuation.confidence is Confidence.LOW


def test_price_spike_is_flagged() -> None:
    comps = [_comp(5_000_000, minutes_ago=10 + index) for index in range(5)]
    comps.append(_comp(8_000_000, minutes_ago=1))

    valuation = build_valuation(_listing(), comps, as_of=NOW)

    assert RiskFlag.PRICE_SPIKE in valuation.risk_flags


def test_concentrated_buyer_is_flagged_as_manipulation() -> None:
    comps = [
        _comp(5_000_000, minutes_ago=index + 1, buyer="whale", seller=f"s{index}")
        for index in range(4)
    ]

    valuation = build_valuation(_listing(), comps, as_of=NOW)

    assert RiskFlag.MANIPULATION in valuation.risk_flags


def test_relaxed_comparables_are_flagged_as_weak() -> None:
    weaker = _features(enchantments={"sharpness": 1})
    comps = [
        _comp(5_000_000, minutes_ago=index + 1, features=weaker)
        for index in range(4)
    ]

    valuation = build_valuation(_listing(), comps, as_of=NOW)

    assert valuation.estimate is not None
    assert valuation.estimate.exact_count == 0
    assert RiskFlag.WEAK_COMPARABLES in valuation.risk_flags


def test_fees_are_charged_on_resale_price_not_buy_price() -> None:
    valuation = build_valuation(_listing(), [_comp(10_000_000, minutes_ago=15)], as_of=NOW)

    assert valuation.fees is not None
    assert valuation.fees.listing == 200_000
    assert valuation.net_profit_median == 10_000_000 - 200_000 - 100_000 - 4_200_000


def test_future_sales_are_ignored() -> None:
    future = ComparableSale(
        auction_id="future",
        price=9_000_000,
        sold_at=NOW + timedelta(minutes=1),
        buyer_uuid=None,
        seller_uuid=None,
        feature_hash=compute_feature_hash(_features()),
        features=_features(),
    )

    valuation = build_valuation(_listing(), [future], as_of=NOW)

    assert valuation.estimate is None


def test_holding_time_uses_sale_cadence() -> None:
    comps = [_comp(5_000_000, minutes_ago=minutes) for minutes in (0, 10, 20)]
    valuation = build_valuation(_listing(), comps, as_of=NOW)

    assert valuation.expected_hold_hours == 1.0


def test_market_ceiling_caps_resale_and_profit() -> None:
    valuation = build_valuation(
        _listing(),
        [_comp(10_000_000, minutes_ago=15)],
        as_of=NOW,
        market_ceiling=5_500_000,
    )

    assert valuation.estimate is not None
    assert valuation.estimate.median == 5_500_000
    assert valuation.estimate.high == 5_500_000
    assert valuation.market_ceiling == 5_500_000
    assert valuation.fees is not None
    assert valuation.net_profit_median == valuation.fees.net - 4_200_000
    assert any("Active market ceiling" in line for line in valuation.reasoning)
