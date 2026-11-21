from collections.abc import Iterable, Iterator, Mapping
from datetime import datetime
from typing import Protocol

from sqlalchemy import select, update
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from ..models import (
    AuctionRow,
    AuctionStatus,
    ItemFeatureRow,
    SaleRow,
    SnapshotRunRow,
    SnapshotStatus,
)
from .schemas import Auction
from .types import AuctionState, RunSummary, SnapshotDiff


class CollectorRepository(Protocol):
    async def start_run(self, started_at: datetime) -> int: ...

    async def load_tracked_auctions(self) -> Mapping[str, AuctionState]: ...

    async def apply_diff(
        self,
        diff: SnapshotDiff,
        *,
        run_id: int,
        observed_at: datetime,
    ) -> None: ...

    async def finish_run(self, summary: RunSummary) -> None: ...

    async def fail_run(self, run_id: int, finished_at: datetime, error: str) -> None: ...


def _chunks(values: Iterable[str], size: int) -> Iterator[list[str]]:
    batch: list[str] = []
    for value in values:
        batch.append(value)
        if len(batch) == size:
            yield batch
            batch = []
    if batch:
        yield batch


def _auction_row(auction: Auction, observed_at: datetime, run_id: int) -> AuctionRow:
    return AuctionRow(
        auction_id=auction.auction_id,
        seller_uuid=auction.seller_uuid,
        profile_id=auction.profile_id,
        item_name=auction.item_name,
        category=auction.category,
        tier=auction.tier,
        starting_bid=auction.starting_bid,
        highest_bid=auction.highest_bid,
        bin=auction.bin,
        start_time=auction.start_time,
        end_time=auction.end_time,
        status=AuctionStatus.ACTIVE.value,
        first_seen_at=observed_at,
        last_seen_at=observed_at,
        last_snapshot_id=run_id,
        raw=auction.raw or None,
    )


class SqlCollectorRepository:
    def __init__(self, sessions: async_sessionmaker[AsyncSession]) -> None:
        self._sessions = sessions

    async def start_run(self, started_at: datetime) -> int:
        async with self._sessions() as session:
            run = SnapshotRunRow(
                started_at=started_at,
                status=SnapshotStatus.RUNNING.value,
            )
            session.add(run)
            await session.commit()
            await session.refresh(run)
            return run.id

    async def load_tracked_auctions(self) -> Mapping[str, AuctionState]:
        async with self._sessions() as session:
            result = await session.execute(
                select(
                    AuctionRow.auction_id,
                    AuctionRow.end_time,
                    AuctionRow.highest_bid,
                    AuctionRow.bin,
                ).where(AuctionRow.status == AuctionStatus.ACTIVE.value)
            )
            return {
                row.auction_id: AuctionState(
                    auction_id=row.auction_id,
                    end_time=row.end_time,
                    highest_bid=row.highest_bid,
                    bin=row.bin,
                )
                for row in result
            }

    async def apply_diff(
        self,
        diff: SnapshotDiff,
        *,
        run_id: int,
        observed_at: datetime,
    ) -> None:
        async with self._sessions() as session:
            new_rows: dict[str, AuctionRow] = {}
            for chunk in _chunks((auction.auction_id for auction in diff.new), 500):
                result = await session.execute(
                    select(AuctionRow).where(AuctionRow.auction_id.in_(chunk))
                )
                new_rows.update({row.auction_id: row for row in result.scalars()})

            for auction in diff.new:
                row = new_rows.get(auction.auction_id)
                if row is None:
                    session.add(_auction_row(auction, observed_at, run_id))
                    continue

                # An auction can reappear after being marked expired (cached/partial feed). Update
                # the existing row instead of inserting a duplicate primary key.
                row.seller_uuid = auction.seller_uuid
                row.profile_id = auction.profile_id
                row.item_name = auction.item_name
                row.category = auction.category
                row.tier = auction.tier
                row.starting_bid = auction.starting_bid
                row.highest_bid = auction.highest_bid
                row.bin = auction.bin
                row.start_time = auction.start_time
                row.end_time = auction.end_time
                row.status = AuctionStatus.ACTIVE.value
                row.last_seen_at = observed_at
                row.last_snapshot_id = run_id
                row.raw = auction.raw or row.raw

            referenced = (
                {auction.auction_id for auction in diff.still_active}
                | {sale.auction_id for sale in diff.sold}
                | {state.auction_id for state in diff.expired}
            )
            rows: dict[str, AuctionRow] = {}
            for chunk in _chunks(referenced, 500):
                result = await session.execute(
                    select(AuctionRow).where(AuctionRow.auction_id.in_(chunk))
                )
                rows.update({row.auction_id: row for row in result.scalars()})

            for auction in diff.still_active:
                row = rows.get(auction.auction_id)
                if row is None:
                    session.add(_auction_row(auction, observed_at, run_id))
                    continue

                changed = (
                    row.highest_bid != auction.highest_bid
                    or row.end_time != auction.end_time
                    or row.bin != auction.bin
                    or row.raw is None
                )
                if changed:
                    row.highest_bid = auction.highest_bid
                    row.bin = auction.bin
                    row.end_time = auction.end_time
                    row.raw = auction.raw or row.raw

            existing_sales: set[str] = set()
            sold_ids = [sale.auction_id for sale in diff.sold]
            for chunk in _chunks(sold_ids, 500):
                result = await session.execute(
                    select(SaleRow.auction_id).where(SaleRow.auction_id.in_(chunk))
                )
                existing_sales.update(
                    value for value in result.scalars() if isinstance(value, str)
                )

            missing_item_ids = [
                sale.auction_id
                for sale in diff.sold
                if sale.auction_id not in existing_sales
                and (rows.get(sale.auction_id) is None
                     or rows[sale.auction_id].item_id is None)
            ]
            feature_item_ids: dict[str, str] = {}
            for chunk in _chunks(missing_item_ids, 500):
                result = await session.execute(
                    select(ItemFeatureRow.auction_id, ItemFeatureRow.item_id).where(
                        ItemFeatureRow.auction_id.in_(chunk)
                    )
                )
                for feature in result.all():
                    if feature.item_id is not None:
                        feature_item_ids[feature.auction_id] = feature.item_id

            for sale in diff.sold:
                row = rows.get(sale.auction_id)
                if row is not None:
                    row.status = AuctionStatus.SOLD.value
                    row.highest_bid = max(row.highest_bid, sale.price)
                    row.last_snapshot_id = run_id

                if sale.auction_id in existing_sales:
                    continue

                session.add(
                    SaleRow(
                        auction_id=sale.auction_id,
                        seller_uuid=sale.seller_uuid or (row.seller_uuid if row else None),
                        buyer_uuid=sale.buyer_uuid,
                        item_id=(
                            row.item_id
                            if row is not None and row.item_id is not None
                            else feature_item_ids.get(sale.auction_id)
                        ),
                        price=sale.price,
                        bin=sale.bin,
                        sold_at=sale.sold_at,
                    )
                )

            for state in diff.expired:
                row = rows.get(state.auction_id)
                if row is None:
                    continue
                row.status = AuctionStatus.EXPIRED.value
                row.last_snapshot_id = run_id

            # One statement refreshes freshness for the whole complete snapshot instead of
            # rewriting every row (and its raw JSON) individually each cycle.
            await session.execute(
                update(AuctionRow)
                .where(AuctionRow.status == AuctionStatus.ACTIVE.value)
                .values(last_seen_at=observed_at, last_snapshot_id=run_id)
            )

            await session.commit()

    async def finish_run(self, summary: RunSummary) -> None:
        async with self._sessions() as session:
            run = await session.get(SnapshotRunRow, summary.run_id)
            if run is None:
                raise KeyError(f"snapshot run {summary.run_id} not found")
            run.finished_at = summary.finished_at
            run.last_updated = summary.last_updated
            run.status = SnapshotStatus.COMPLETED.value
            run.pages_fetched = summary.pages_fetched
            run.auctions_seen = summary.auctions_seen
            run.new_count = summary.new_count
            run.active_count = summary.active_count
            run.sold_count = summary.sold_count
            run.expired_count = summary.expired_count
            run.unknown_sales = summary.unknown_sales
            await session.commit()

    async def fail_run(self, run_id: int, finished_at: datetime, error: str) -> None:
        async with self._sessions() as session:
            run = await session.get(SnapshotRunRow, run_id)
            if run is None:
                return
            run.finished_at = finished_at
            run.status = SnapshotStatus.FAILED.value
            run.error = error[:2000]
            await session.commit()
