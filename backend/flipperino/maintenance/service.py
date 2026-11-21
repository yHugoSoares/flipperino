from dataclasses import dataclass
from datetime import UTC, datetime, timedelta
from typing import Any

from sqlalchemy import delete, select
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from ..models import (
    AlertRow,
    AuctionRow,
    AuctionStatus,
    ItemFeatureRow,
    SaleRow,
    SnapshotRunRow,
    ValuationRow,
)


@dataclass(frozen=True, slots=True)
class CleanupSummary:
    cutoff: datetime
    sales_deleted: int
    alerts_deleted: int
    valuations_deleted: int
    features_deleted: int
    auctions_deleted: int
    snapshot_runs_deleted: int


def utcnow() -> datetime:
    return datetime.now(UTC)


def _rows(result: Any) -> int:
    return int(result.rowcount or 0)


class CleanupService:
    """Deletes data older than the retention window.

    Comparables use a 7-day window, so the default 30-day retention keeps all valuation inputs
    while bounding raw JSON growth. Active listings are never deleted here.
    """

    def __init__(
        self,
        sessions: async_sessionmaker[AsyncSession],
        *,
        clock: Any = utcnow,
    ) -> None:
        self._sessions = sessions
        self._clock = clock

    async def run(self, retention_days: int) -> CleanupSummary:
        now = self._clock()
        cutoff = now - timedelta(days=retention_days)

        def expired_auction_ids() -> Any:
            return select(AuctionRow.auction_id).where(
                AuctionRow.status != AuctionStatus.ACTIVE.value,
                AuctionRow.last_seen_at < cutoff,
            )

        async with self._sessions() as session:
            sales = await session.execute(
                delete(SaleRow).where(SaleRow.sold_at < cutoff)
            )
            alerts = await session.execute(
                delete(AlertRow).where(AlertRow.auction_id.in_(expired_auction_ids()))
            )
            valuations = await session.execute(
                delete(ValuationRow).where(ValuationRow.auction_id.in_(expired_auction_ids()))
            )
            features = await session.execute(
                delete(ItemFeatureRow).where(ItemFeatureRow.auction_id.in_(expired_auction_ids()))
            )
            auctions = await session.execute(
                delete(AuctionRow).where(AuctionRow.auction_id.in_(expired_auction_ids()))
            )
            runs = await session.execute(
                delete(SnapshotRunRow).where(SnapshotRunRow.started_at < cutoff)
            )
            await session.commit()

        return CleanupSummary(
            cutoff=cutoff,
            sales_deleted=_rows(sales),
            alerts_deleted=_rows(alerts),
            valuations_deleted=_rows(valuations),
            features_deleted=_rows(features),
            auctions_deleted=_rows(auctions),
            snapshot_runs_deleted=_rows(runs),
        )
