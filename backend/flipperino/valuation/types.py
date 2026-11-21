from dataclasses import dataclass
from datetime import date, datetime
from enum import StrEnum

from ..normalizer.features import ItemFeatures
from .fees import FeeBreakdown


class Confidence(StrEnum):
    LOW = "low"
    MED = "med"
    HIGH = "high"


class RiskFlag(StrEnum):
    LOW_VOLUME = "LOW_VOLUME"
    PRICE_SPIKE = "PRICE_SPIKE"
    MANIPULATION = "MANIPULATION"
    STALE_DATA = "STALE_DATA"
    WEAK_COMPARABLES = "WEAK_COMPARABLES"


@dataclass(frozen=True, slots=True)
class ComparableSale:
    auction_id: str
    price: int
    sold_at: datetime
    buyer_uuid: str | None
    seller_uuid: str | None
    feature_hash: str
    features: ItemFeatures


@dataclass(frozen=True, slots=True)
class Comparable:
    auction_id: str
    price: int
    sold_at: datetime
    similarity: float
    weight: float
    age_hours: float
    exact: bool
    buyer_uuid: str | None
    seller_uuid: str | None


@dataclass(frozen=True, slots=True)
class ResaleEstimate:
    low: int
    median: int
    high: int
    comparable_count: int
    exact_count: int
    effective_sample_size: float
    average_similarity: float
    newest_comparable_at: datetime | None
    comparables: tuple[Comparable, ...]


@dataclass(frozen=True, slots=True)
class ListingSnapshot:
    auction_id: str
    item_name: str
    buy_price: int
    feature_hash: str
    features: ItemFeatures
    first_seen_at: datetime
    bin: bool


@dataclass(frozen=True, slots=True)
class Valuation:
    auction_id: str
    item_id: str
    feature_hash: str
    buy_price: int
    as_of: datetime
    estimate: ResaleEstimate | None
    fees: FeeBreakdown | None
    net_profit_low: int | None
    net_profit_median: int | None
    net_profit_high: int | None
    margin: float | None
    confidence: Confidence
    risk_flags: tuple[RiskFlag, ...]
    expected_hold_hours: float
    reasoning: tuple[str, ...]
    model_version: str
    window_hours: int
    half_life_hours: float
    min_similarity: float
    fee_schedule_effective_from: date
    fees_in_game_verified: bool
    market_ceiling: int | None = None


@dataclass(frozen=True, slots=True)
class ReplayTarget:
    auction_id: str
    item_name: str
    buy_price: int
    realized_price: int
    sold_at: datetime
    first_seen_at: datetime
    feature_hash: str
    features: ItemFeatures


@dataclass(frozen=True, slots=True)
class ReplayPrediction:
    auction_id: str
    item_name: str
    as_of: datetime
    sold_at: datetime
    buy_price: int
    realized_price: int
    predicted_low: int | None
    predicted_median: int | None
    predicted_high: int | None
    comparable_count: int
    confidence: Confidence | None
    risk_flags: tuple[RiskFlag, ...]


@dataclass(frozen=True, slots=True)
class ConfidenceMetrics:
    count: int
    mae: float
    range_coverage: float


@dataclass(frozen=True, slots=True)
class ReplayMetrics:
    evaluated: int
    skipped_no_comps: int
    mae: float | None
    mape: float | None
    range_coverage: float | None
    mean_bias: float | None
    by_confidence: dict[str, ConfidenceMetrics]


@dataclass(frozen=True, slots=True)
class ReplayResult:
    metrics: ReplayMetrics
    predictions: tuple[ReplayPrediction, ...]
