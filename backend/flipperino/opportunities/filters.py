from collections.abc import Mapping, Sequence
from typing import Annotated

from pydantic import BaseModel, ConfigDict, Field, StringConstraints

from ..normalizer.categories import Category
from ..valuation.types import Confidence
from .types import Opportunity

ItemId = Annotated[str, StringConstraints(min_length=1, max_length=64)]

_CONFIDENCE_ORDER: dict[Confidence, int] = {
    Confidence.LOW: 0,
    Confidence.MED: 1,
    Confidence.HIGH: 2,
}


class OpportunityFilters(BaseModel):
    model_config = ConfigDict(extra="forbid")

    min_profit: int = Field(default=0, ge=0)
    min_margin: float = Field(default=0.0, ge=0.0, le=1.0)
    min_confidence: Confidence = Confidence.MED
    max_price: int | None = Field(default=None, ge=0)
    purse: int | None = Field(default=None, ge=0)
    categories: list[Category] = Field(default_factory=list, max_length=12)
    blacklist: list[ItemId] = Field(default_factory=list, max_length=128)
    whitelist: list[ItemId] = Field(default_factory=list, max_length=128)
    limit: int = Field(default=100, ge=1, le=500)


def parse_query_filters(params: Mapping[str, str]) -> OpportunityFilters:
    """Parse comma-separated WebSocket/REST query parameters into validated filters."""

    return OpportunityFilters(
        min_profit=_int_value(params.get("min_profit"), 0),
        min_margin=_float_value(params.get("min_margin"), 0.0),
        min_confidence=_confidence_value(params.get("min_confidence")),
        max_price=_optional_int(params.get("max_price")),
        purse=_optional_int(params.get("purse")),
        categories=[Category(value) for value in _csv(params.get("categories"))],
        blacklist=_csv(params.get("blacklist")),
        whitelist=_csv(params.get("whitelist")),
        limit=_int_value(params.get("limit"), 100),
    )


def rank_opportunities(
    opportunities: Sequence[Opportunity],
    filters: OpportunityFilters,
) -> list[Opportunity]:
    selected = [
        opportunity for opportunity in opportunities if matches_filters(opportunity, filters)
    ]

    selected.sort(
        key=lambda item: (
            -item.net_profit,
            -item.margin,
            item.expected_hold_hours,
            -_CONFIDENCE_ORDER[item.confidence],
        )
    )
    return selected[: filters.limit]


def matches_filters(opportunity: Opportunity, filters: OpportunityFilters) -> bool:
    price_cap = _price_cap(filters)
    blacklist = {value.upper() for value in filters.blacklist}
    whitelist = {value.upper() for value in filters.whitelist}
    item_id = opportunity.item_id.upper()

    if opportunity.net_profit < filters.min_profit:
        return False
    if opportunity.margin < filters.min_margin:
        return False
    if _CONFIDENCE_ORDER[opportunity.confidence] < _CONFIDENCE_ORDER[filters.min_confidence]:
        return False
    if price_cap is not None and opportunity.buy_price > price_cap:
        return False
    if filters.categories and opportunity.category not in filters.categories:
        return False
    if item_id in blacklist:
        return False
    return not whitelist or item_id in whitelist


def _price_cap(filters: OpportunityFilters) -> int | None:
    caps = [value for value in (filters.max_price, filters.purse) if value is not None]
    return min(caps) if caps else None


def _csv(value: str | None) -> list[str]:
    if not value:
        return []
    return [part.strip() for part in value.split(",") if part.strip()]


def _int_value(value: str | None, default: int) -> int:
    if value is None or value == "":
        return default
    return int(value)


def _optional_int(value: str | None) -> int | None:
    if value is None or value == "":
        return None
    return int(value)


def _float_value(value: str | None, default: float) -> float:
    if value is None or value == "":
        return default
    return float(value)


def _confidence_value(value: str | None) -> Confidence:
    if not value:
        return Confidence.MED
    return Confidence(value.lower())
