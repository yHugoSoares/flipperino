"""Auction collector: HTTP client, snapshot diffing, and persistence."""

from .client import CollectorError, CollectorHTTPError, HypixelAuctionsClient, SnapshotFetch
from .diff import diff_snapshots
from .repository import CollectorRepository, SqlCollectorRepository
from .service import CollectorService
from .types import AuctionState, RunSummary, SaleEvent, SnapshotDiff

__all__ = [
    "AuctionState",
    "CollectorError",
    "CollectorHTTPError",
    "CollectorRepository",
    "CollectorService",
    "HypixelAuctionsClient",
    "RunSummary",
    "SaleEvent",
    "SnapshotDiff",
    "SnapshotFetch",
    "SqlCollectorRepository",
    "diff_snapshots",
]
