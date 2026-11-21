from dataclasses import dataclass
from datetime import datetime

from .schemas import Auction


@dataclass(frozen=True, slots=True)
class AuctionState:
    """Minimal state needed to classify an auction that vanished from the active feed."""

    auction_id: str
    end_time: datetime | None
    highest_bid: int
    bin: bool


@dataclass(frozen=True, slots=True)
class SaleEvent:
    auction_id: str
    seller_uuid: str | None
    buyer_uuid: str | None
    price: int
    bin: bool
    sold_at: datetime


@dataclass(frozen=True, slots=True)
class SnapshotDiff:
    """Result of comparing two active-auction snapshots plus the ended-auction feed."""

    new: tuple[Auction, ...]
    still_active: tuple[Auction, ...]
    sold: tuple[SaleEvent, ...]
    expired: tuple[AuctionState, ...]
    unknown_sales: int
    duplicate_ids: int
    expired_early: int


@dataclass(frozen=True, slots=True)
class SnapshotMeta:
    pages_fetched: int
    total_pages: int
    auctions_seen: int
    last_updated: datetime | None
    duplicate_ids: int


@dataclass(frozen=True, slots=True)
class RunSummary:
    run_id: int
    pages_fetched: int
    auctions_seen: int
    new_count: int
    active_count: int
    sold_count: int
    expired_count: int
    unknown_sales: int
    last_updated: datetime | None
    finished_at: datetime
