from datetime import UTC, datetime
from typing import Any

from pydantic import BaseModel, ConfigDict, Field, field_validator, model_validator


def _to_datetime(value: Any) -> datetime | None:
    if value is None:
        return None
    if isinstance(value, datetime):
        return value if value.tzinfo is not None else value.replace(tzinfo=UTC)
    if isinstance(value, (int, float)):
        return datetime.fromtimestamp(value / 1000, tz=UTC)
    if isinstance(value, str):
        return datetime.fromisoformat(value.replace("Z", "+00:00"))
    raise ValueError(f"unsupported timestamp value: {value!r}")


class Auction(BaseModel):
    """One active auction from GET /v2/skyblock/auctions."""

    model_config = ConfigDict(populate_by_name=True, extra="allow")

    auction_id: str = Field(alias="uuid")
    seller_uuid: str | None = Field(default=None, alias="auctioneer")
    profile_id: str | None = None
    item_name: str = ""
    item_lore: str = ""
    extra: str = ""
    category: str = ""
    tier: str = ""
    starting_bid: int = 0
    highest_bid: int = Field(default=0, alias="highest_bid_amount")
    bin: bool = False
    start_time: datetime | None = Field(default=None, alias="start")
    end_time: datetime | None = Field(default=None, alias="end")
    claimed: bool = False
    raw: dict[str, Any] = Field(default_factory=dict, exclude=True)

    @model_validator(mode="before")
    @classmethod
    def _fallback_auction_id(cls, data: Any) -> Any:
        if isinstance(data, dict) and not data.get("uuid") and data.get("_id"):
            return {**data, "uuid": data["_id"]}
        return data

    @field_validator("start_time", "end_time", mode="before")
    @classmethod
    def _parse_timestamp(cls, value: Any) -> datetime | None:
        return _to_datetime(value)


class AuctionPage(BaseModel):
    model_config = ConfigDict(populate_by_name=True, extra="ignore")

    success: bool
    page: int = 0
    total_pages: int = Field(default=0, alias="totalPages")
    total_auctions: int = Field(default=0, alias="totalAuctions")
    last_updated: datetime | None = Field(default=None, alias="lastUpdated")
    auctions: list[Auction] = Field(default_factory=list)

    @field_validator("last_updated", mode="before")
    @classmethod
    def _parse_timestamp(cls, value: Any) -> datetime | None:
        return _to_datetime(value)


class EndedAuction(BaseModel):
    """One entry from GET /v2/skyblock/auctions_ended."""

    model_config = ConfigDict(populate_by_name=True, extra="allow")

    auction_id: str = Field(alias="auction_id")
    seller_uuid: str | None = Field(default=None, alias="seller")
    buyer_uuid: str | None = Field(default=None, alias="buyer")
    price: int = 0
    bin: bool = False
    sold_at: datetime | None = Field(default=None, alias="timestamp")
    raw: dict[str, Any] = Field(default_factory=dict, exclude=True)

    @field_validator("sold_at", mode="before")
    @classmethod
    def _parse_timestamp(cls, value: Any) -> datetime | None:
        return _to_datetime(value)


class EndedPage(BaseModel):
    model_config = ConfigDict(populate_by_name=True, extra="ignore")

    success: bool
    auctions: list[EndedAuction] = Field(default_factory=list)
