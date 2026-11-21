from dataclasses import dataclass
from datetime import date
from decimal import ROUND_FLOOR, Decimal


@dataclass(frozen=True, slots=True)
class FeeTier:
    """Inclusive price band for the BIN listing fee."""

    min_price: int
    max_price: int | None
    rate: Decimal


@dataclass(frozen=True, slots=True)
class FeeBreakdown:
    listing: int
    collection: int
    total: int
    net: int


@dataclass(frozen=True, slots=True)
class FeeSchedule:
    """Dated fee table.

    `in_game_verified` stays false until real fee observations are recorded; the source is kept so
    an explanation can state exactly which table was used.
    """

    effective_from: date
    source: str
    in_game_verified: bool
    bin_tiers: tuple[FeeTier, ...]
    collection_rate: Decimal
    collection_threshold: int
    collection_min_net: int

    def bin_listing_fee(self, price: int) -> int:
        price = max(0, int(price))
        for tier in self.bin_tiers:
            if price >= tier.min_price and (tier.max_price is None or price <= tier.max_price):
                return _floor_fee(price, tier.rate)
        return 0

    def collection_tax(self, price: int) -> int:
        price = max(0, int(price))
        if price <= self.collection_threshold:
            return 0
        raw = _floor_fee(price, self.collection_rate)
        # Tax can never push the seller's net below the configured floor.
        cap = max(0, price - self.collection_min_net)
        return min(raw, cap)

    def breakdown(self, price: int) -> FeeBreakdown:
        price = max(0, int(price))
        listing = self.bin_listing_fee(price)
        collection = self.collection_tax(price)
        total = listing + collection
        return FeeBreakdown(
            listing=listing,
            collection=collection,
            total=total,
            net=max(0, price - total),
        )


def _floor_fee(price: int, rate: Decimal) -> int:
    return int((Decimal(price) * rate).to_integral_value(rounding=ROUND_FLOOR))


# Source: Hypixel SkyBlock Wiki, Auction House -> Fees and Taxes, accessed 2026-11-20.
# BIN listing: 1% below 10M, 2% from 10M through 100M, 2.5% above 100M.
# Collection: up to 1% above 1M, capped so the seller nets at least 1M.
FEES_2026_11 = FeeSchedule(
    effective_from=date(2026, 11, 20),
    source="Hypixel SkyBlock Wiki: Auction House fees (docs-only verification)",
    in_game_verified=False,
    bin_tiers=(
        FeeTier(min_price=0, max_price=9_999_999, rate=Decimal("0.01")),
        FeeTier(min_price=10_000_000, max_price=100_000_000, rate=Decimal("0.02")),
        FeeTier(min_price=100_000_001, max_price=None, rate=Decimal("0.025")),
    ),
    collection_rate=Decimal("0.01"),
    collection_threshold=1_000_000,
    collection_min_net=1_000_000,
)

CURRENT_FEES = FEES_2026_11
