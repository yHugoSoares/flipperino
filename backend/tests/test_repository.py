import asyncio
from datetime import UTC, datetime

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)
from sqlalchemy.pool import StaticPool

from flipperino.collector.repository import SqlCollectorRepository
from flipperino.collector.schemas import Auction
from flipperino.collector.types import AuctionState, RunSummary, SaleEvent, SnapshotDiff
from flipperino.models import AuctionRow, AuctionStatus, Base, SaleRow, SnapshotRunRow

NOW = datetime(2026, 11, 19, 20, 0, tzinfo=UTC)


def _auction(auction_id: str) -> Auction:
    return Auction.model_validate(
        {
            "uuid": auction_id,
            "auctioneer": "seller",
            "item_name": f"Item {auction_id}",
            "category": "misc",
            "tier": "RARE",
            "starting_bid": 100,
            "highest_bid_amount": 0,
            "bin": True,
            "start": NOW,
            "end": NOW,
        }
    )


def _state(auction_id: str) -> AuctionState:
    return AuctionState(auction_id=auction_id, end_time=NOW, highest_bid=0, bin=True)


def _diff(
    *,
    new: tuple[Auction, ...] = (),
    still_active: tuple[Auction, ...] = (),
    sold: tuple[SaleEvent, ...] = (),
    expired: tuple[AuctionState, ...] = (),
) -> SnapshotDiff:
    return SnapshotDiff(
        new=new,
        still_active=still_active,
        sold=sold,
        expired=expired,
        unknown_sales=0,
        duplicate_ids=0,
        expired_early=0,
    )


def _summary(run_id: int, new_count: int, active_count: int, sold: int, expired: int) -> RunSummary:
    return RunSummary(
        run_id=run_id,
        pages_fetched=1,
        auctions_seen=new_count + active_count,
        new_count=new_count,
        active_count=active_count,
        sold_count=sold,
        expired_count=expired,
        unknown_sales=0,
        last_updated=NOW,
        finished_at=NOW,
    )


async def _repo() -> tuple[AsyncEngine, SqlCollectorRepository, async_sessionmaker[AsyncSession]]:
    engine = create_async_engine(
        "sqlite+aiosqlite://",
        poolclass=StaticPool,
        connect_args={"check_same_thread": False},
    )
    async with engine.begin() as connection:
        await connection.run_sync(Base.metadata.create_all)
    sessions = async_sessionmaker(engine, expire_on_commit=False)
    return engine, SqlCollectorRepository(sessions), sessions


def test_persists_statuses_and_is_idempotent_for_sales() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _repo()
        try:
            run_id = await repository.start_run(NOW)
            await repository.apply_diff(
                _diff(new=(_auction("a"), _auction("b"), _auction("c"))),
                run_id=run_id,
                observed_at=NOW,
            )
            await repository.finish_run(_summary(run_id, 3, 0, 0, 0))

            tracked = await repository.load_tracked_auctions()
            assert set(tracked) == {"a", "b", "c"}

            run_id = await repository.start_run(NOW)
            sale = SaleEvent(
                auction_id="c",
                seller_uuid="seller",
                buyer_uuid="buyer",
                price=500,
                bin=True,
                sold_at=NOW,
            )
            sold_diff = _diff(
                still_active=(_auction("a"),),
                sold=(sale,),
                expired=(_state("b"),),
            )
            await repository.apply_diff(sold_diff, run_id=run_id, observed_at=NOW)
            await repository.finish_run(_summary(run_id, 0, 1, 1, 1))

            async with sessions() as session:
                a = await session.get(AuctionRow, "a")
                b = await session.get(AuctionRow, "b")
                c = await session.get(AuctionRow, "c")
                assert a is not None and a.status == AuctionStatus.ACTIVE.value
                assert b is not None and b.status == AuctionStatus.EXPIRED.value
                assert c is not None and c.status == AuctionStatus.SOLD.value

                sales = await session.scalar(select(func.count()).select_from(SaleRow))
                assert sales == 1

                run = await session.get(SnapshotRunRow, run_id)
                assert run is not None and run.status == "completed"
                assert run.sold_count == 1

            await repository.apply_diff(sold_diff, run_id=run_id, observed_at=NOW)
            async with sessions() as session:
                sales = await session.scalar(select(func.count()).select_from(SaleRow))
                assert sales == 1
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_fail_run_records_error() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _repo()
        try:
            run_id = await repository.start_run(NOW)
            await repository.fail_run(run_id, NOW, "boom")

            async with sessions() as session:
                run = await session.get(SnapshotRunRow, run_id)
                assert run is not None
                assert run.status == "failed"
                assert run.error == "boom"
                assert run.finished_at is not None
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_reappearing_expired_auction_updates_instead_of_duplicating() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _repo()
        try:
            run_id = await repository.start_run(NOW)
            await repository.apply_diff(_diff(new=(_auction("a"),)), run_id=run_id, observed_at=NOW)
            await repository.finish_run(_summary(run_id, 1, 0, 0, 0))

            first_seen = NOW.replace(hour=1)
            async with sessions() as session:
                row = await session.get(AuctionRow, "a")
                assert row is not None
                row.status = AuctionStatus.EXPIRED.value
                row.first_seen_at = first_seen
                await session.commit()

            run_id = await repository.start_run(NOW)
            await repository.apply_diff(_diff(new=(_auction("a"),)), run_id=run_id, observed_at=NOW)
            await repository.finish_run(_summary(run_id, 1, 0, 0, 0))

            async with sessions() as session:
                row = await session.get(AuctionRow, "a")
                assert row is not None
                assert row.status == AuctionStatus.ACTIVE.value
                assert row.first_seen_at.replace(tzinfo=UTC) == first_seen
                count = await session.scalar(select(func.count()).select_from(AuctionRow))
                assert count == 1
        finally:
            await engine.dispose()

    asyncio.run(scenario())
