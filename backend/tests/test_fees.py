from datetime import date
from decimal import Decimal

from flipperino.valuation.fees import FEES_2026_11, FeeSchedule, FeeTier


def test_bin_listing_fee_tiers_and_boundaries() -> None:
    schedule = FEES_2026_11

    assert schedule.bin_listing_fee(0) == 0
    assert schedule.bin_listing_fee(-10) == 0
    assert schedule.bin_listing_fee(1_000_000) == 10_000
    assert schedule.bin_listing_fee(9_999_999) == 99_999
    assert schedule.bin_listing_fee(10_000_000) == 200_000
    assert schedule.bin_listing_fee(100_000_000) == 2_000_000
    assert schedule.bin_listing_fee(100_000_001) == 2_500_000


def test_collection_tax_starts_above_one_million_and_is_capped() -> None:
    schedule = FEES_2026_11

    assert schedule.collection_tax(1_000_000) == 0
    assert schedule.collection_tax(1_000_001) == 1
    assert schedule.collection_tax(1_005_000) == 5_000
    assert schedule.collection_tax(2_000_000) == 20_000
    assert schedule.collection_tax(200_000_000) == 2_000_000


def test_breakdown_nets_the_seller() -> None:
    breakdown = FEES_2026_11.breakdown(5_600_000)

    assert breakdown.listing == 56_000
    assert breakdown.collection == 56_000
    assert breakdown.total == 112_000
    assert breakdown.net == 5_488_000


def test_schedule_records_docs_only_verification() -> None:
    assert FEES_2026_11.in_game_verified is False
    assert FEES_2026_11.effective_from == date(2026, 11, 20)
    assert "Wiki" in FEES_2026_11.source


def test_custom_schedule_is_honored() -> None:
    schedule = FeeSchedule(
        effective_from=date(2027, 1, 1),
        source="test",
        in_game_verified=True,
        bin_tiers=(FeeTier(min_price=0, max_price=None, rate=Decimal("0.05")),),
        collection_rate=Decimal("0"),
        collection_threshold=0,
        collection_min_net=0,
    )

    assert schedule.bin_listing_fee(1_000) == 50
    assert schedule.breakdown(1_000).net == 950
