from datetime import UTC, datetime

import pytest

from flipperino.normalizer.categories import Category
from flipperino.opportunities.filters import (
    OpportunityFilters,
    matches_filters,
    parse_query_filters,
    rank_opportunities,
)
from flipperino.opportunities.types import Opportunity
from flipperino.valuation.types import Confidence

NOW = datetime(2026, 11, 21, 12, 0, tzinfo=UTC)


def _opportunity(
    *,
    auction_id: str = "a",
    item_id: str = "HYPERION",
    net_profit: int = 1_000_000,
    margin: float = 0.2,
    confidence: Confidence = Confidence.MED,
    buy_price: int = 4_000_000,
    hold: float = 10.0,
    category: Category = Category.DUNGEON_WEAPON,
) -> Opportunity:
    return Opportunity(
        id=f"opp_{auction_id}",
        auction_id=auction_id,
        item_id=item_id,
        item_name="Heroic Hyperion",
        tier="MYTHIC",
        category=category,
        feature_hash="9f2c4a7d1e5b8c30",
        buy_price=buy_price,
        resale_low=buy_price + 500_000,
        resale_median=buy_price + 1_000_000,
        resale_high=buy_price + 1_500_000,
        net_profit=net_profit,
        margin=margin,
        confidence=confidence,
        expected_hold_hours=hold,
        risk_flags=(),
        ends_at=NOW,
        updated_at=NOW,
    )


def test_ranks_by_profit_then_margin_then_holding_time() -> None:
    items = [
        _opportunity(auction_id="low", net_profit=1_000_000, margin=0.5),
        _opportunity(auction_id="high", net_profit=2_000_000, margin=0.1),
        _opportunity(auction_id="same-profit", net_profit=2_000_000, margin=0.4),
    ]

    ranked = rank_opportunities(items, OpportunityFilters())

    assert [item.auction_id for item in ranked] == ["same-profit", "high", "low"]


def test_purse_and_max_price_are_hard_caps() -> None:
    items = [
        _opportunity(auction_id="cheap", buy_price=2_000_000),
        _opportunity(auction_id="mid", buy_price=8_000_000),
        _opportunity(auction_id="expensive", buy_price=20_000_000),
    ]

    ranked = rank_opportunities(items, OpportunityFilters(purse=10_000_000))
    assert {item.auction_id for item in ranked} == {"cheap", "mid"}

    ranked = rank_opportunities(
        items,
        OpportunityFilters(max_price=5_000_000, purse=10_000_000),
    )
    assert {item.auction_id for item in ranked} == {"cheap"}


def test_confidence_profit_margin_and_categories_filter() -> None:
    items = [
        _opportunity(auction_id="med", confidence=Confidence.MED),
        _opportunity(
            auction_id="high",
            confidence=Confidence.HIGH,
            net_profit=5_000_000,
            margin=0.6,
        ),
        _opportunity(
            auction_id="pet",
            category=Category.PET,
            confidence=Confidence.HIGH,
            net_profit=5_000_000,
        ),
    ]

    ranked = rank_opportunities(
        items,
        OpportunityFilters(
            min_profit=2_000_000,
            min_margin=0.3,
            min_confidence=Confidence.HIGH,
            categories=[Category.DUNGEON_WEAPON],
        ),
    )

    assert [item.auction_id for item in ranked] == ["high"]


def test_blacklist_and_whitelist_use_item_ids() -> None:
    items = [
        _opportunity(auction_id="a", item_id="HYPERION"),
        _opportunity(auction_id="b", item_id="TERMINATOR"),
    ]

    blacklisted = rank_opportunities(
        items,
        OpportunityFilters(blacklist=["hyperion"]),
    )
    whitelisted = rank_opportunities(
        items,
        OpportunityFilters(whitelist=["TERMINATOR"]),
    )
    assert [item.auction_id for item in blacklisted] == ["b"]
    assert [item.auction_id for item in whitelisted] == ["b"]


def test_matches_filters_is_consistent_with_ranking() -> None:
    item = _opportunity()
    filters = OpportunityFilters(min_profit=1_000_000, purse=5_000_000)

    assert matches_filters(item, filters)
    assert matches_filters(item, OpportunityFilters(min_profit=2_000_000)) is False


def test_default_filters_require_medium_confidence() -> None:
    low = _opportunity(confidence=Confidence.LOW, net_profit=5_000_000)
    medium = _opportunity(auction_id="b", confidence=Confidence.MED, net_profit=1_000_000)

    ranked = rank_opportunities([low, medium], OpportunityFilters())

    assert [item.auction_id for item in ranked] == ["b"]
    assert parse_query_filters({}).min_confidence is Confidence.MED


def test_parse_query_filters_accepts_comma_lists_and_caps() -> None:
    filters = parse_query_filters(
        {
            "min_profit": "500000",
            "min_margin": "0.15",
            "min_confidence": "med",
            "purse": "10000000",
            "categories": "PET, DUNGEON_ARMOR",
            "blacklist": "hyperion, terminator",
            "whitelist": "golden_dragon",
            "limit": "50",
        }
    )

    assert filters.min_profit == 500_000
    assert filters.min_margin == 0.15
    assert filters.min_confidence is Confidence.MED
    assert filters.purse == 10_000_000
    assert filters.categories == [Category.PET, Category.DUNGEON_ARMOR]
    assert filters.blacklist == ["hyperion", "terminator"]
    assert filters.whitelist == ["golden_dragon"]
    assert filters.limit == 50


def test_parse_query_filters_rejects_invalid_values() -> None:
    with pytest.raises(ValueError):
        parse_query_filters({"min_confidence": "certain"})
    with pytest.raises(ValueError):
        parse_query_filters({"categories": "ENCHANTED_BOOK"})
