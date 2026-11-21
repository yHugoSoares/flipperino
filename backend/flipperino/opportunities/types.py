from dataclasses import dataclass
from datetime import datetime
from typing import Any

from ..normalizer.categories import Category
from ..valuation.types import Confidence, ListingSnapshot, RiskFlag


@dataclass(frozen=True, slots=True)
class Opportunity:
    id: str
    auction_id: str
    item_id: str
    item_name: str
    tier: str
    category: Category
    feature_hash: str
    buy_price: int
    resale_low: int
    resale_median: int
    resale_high: int
    net_profit: int
    margin: float
    confidence: Confidence
    expected_hold_hours: float
    risk_flags: tuple[RiskFlag, ...]
    ends_at: datetime
    updated_at: datetime

    def as_payload(self) -> dict[str, Any]:
        return {
            "id": self.id,
            "auctionId": self.auction_id,
            "item": {
                "itemId": self.item_id,
                "name": self.item_name,
                "tier": self.tier,
                "category": self.category.value,
                "featureHash": self.feature_hash,
            },
            "buyPrice": self.buy_price,
            "resale": {
                "low": self.resale_low,
                "median": self.resale_median,
                "high": self.resale_high,
            },
            "netProfit": self.net_profit,
            "margin": self.margin,
            "confidence": self.confidence.value,
            "expectedHoldHours": self.expected_hold_hours,
            "riskFlags": [flag.value for flag in self.risk_flags],
            "endsAt": self.ends_at.isoformat(),
            "updatedAt": self.updated_at.isoformat(),
        }


@dataclass(frozen=True, slots=True)
class CandidateListing:
    listing: ListingSnapshot
    end_time: datetime


@dataclass(frozen=True, slots=True)
class RefreshSummary:
    candidates: int
    valued: int
    skipped: int
    ranked: int
    published: int
