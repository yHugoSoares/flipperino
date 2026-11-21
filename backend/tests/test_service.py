import asyncio
from collections.abc import Sequence
from datetime import UTC, datetime

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)
from sqlalchemy.pool import StaticPool

from flipperino.collector.client import CollectorError, SnapshotFetch
from flipperino.collector.repository import SqlCollectorRepository
from flipperino.collector.schemas import Auction, EndedAuction
from flipperino.collector.service import CollectorService
from flipperino.models import Base, SaleRow, SnapshotRunRow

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


def _snapshot(*auction_ids: str) -> SnapshotFetch:
    return SnapshotFetch(
        auctions=tuple(_auction(auction_id) for auction_id in auction_ids),
        pages_fetched=1,
        total_pages=1,
        last_updated=NOW,
        duplicate_ids=0,
    )


class FakeSource:
    def __init__(self) -> None:
        self.snapshot = _snapshot()
        self.ended: tuple[EndedAuction, ...] = ()
        self.failure: Exception | None = None

    async def fetch_all(self, *, max_pages: int = 0, page_delay: float = 0.0) -> SnapshotFetch:
        if self.failure is not None:
            raise self.failure
        return self.snapshot

    async def fetch_ended(self) -> Sequence[EndedAuction]:
        return self.ended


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


def test_run_once_persists_diff_and_summary() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _repo()
        try:
            source = FakeSource()
            service = CollectorService(source, repository, clock=lambda: NOW)

            source.snapshot = _snapshot("a", "b")
            first = await service.run_once()
            assert first.new_count == 2
            assert first.sold_count == 0

            source.snapshot = _snapshot("a")
            source.ended = (
                EndedAuction.model_validate(
                    {
                        "auction_id": "b",
                        "seller": "seller",
                        "buyer": "buyer",
                        "timestamp": NOW,
                        "price": 900,
                        "bin": True,
                    }
                ),
            )
            second = await service.run_once()
            assert second.active_count == 1
            assert second.sold_count == 1

            async with sessions() as session:
                runs = await session.scalar(select(func.count()).select_from(SnapshotRunRow))
                sales = await session.scalar(select(func.count()).select_from(SaleRow))
                assert runs == 2
                assert sales == 1
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_run_once_marks_failed_run_and_reraises() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _repo()
        try:
            source = FakeSource()
            source.failure = CollectorError("upstream down")
            service = CollectorService(source, repository, clock=lambda: NOW)

            try:
                await service.run_once()
            except CollectorError:
                pass
            else:
                raise AssertionError("expected CollectorError")

            async with sessions() as session:
                run = await session.scalar(select(SnapshotRunRow))
                assert run is not None
                assert run.status == "failed"
                assert run.error == "upstream down"
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_partial_snapshot_is_refused() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _repo()
        try:
            source = FakeSource()
            source.snapshot = SnapshotFetch(
                auctions=(_auction("a"),),
                pages_fetched=1,
                total_pages=4,
                last_updated=NOW,
                duplicate_ids=0,
            )
            service = CollectorService(source, repository, clock=lambda: NOW)

            try:
                await service.run_once()
            except CollectorError as exc:
                assert "incomplete snapshot" in str(exc)
            else:
                raise AssertionError("expected CollectorError")

            async with sessions() as session:
                run = await session.scalar(select(SnapshotRunRow))
                assert run is not None
                assert run.status == "failed"
        finally:
            await engine.dispose()

    asyncio.run(scenario())
