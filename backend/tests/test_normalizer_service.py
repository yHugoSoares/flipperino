import asyncio
from datetime import UTC, datetime

from sqlalchemy import select
from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)
from sqlalchemy.pool import StaticPool

from flipperino.models import AuctionRow, Base, ItemFeatureRow
from flipperino.normalizer.features import NORMALIZER_VERSION
from flipperino.normalizer.repository import SqlNormalizerRepository
from flipperino.normalizer.service import NormalizerService
from tests.fixtures_loader import SampleItem, load_sample

NOW = datetime(2026, 11, 20, 9, 0, tzinfo=UTC)


async def _setup() -> tuple[AsyncEngine, async_sessionmaker[AsyncSession]]:
    engine = create_async_engine(
        "sqlite+aiosqlite://",
        poolclass=StaticPool,
        connect_args={"check_same_thread": False},
    )
    async with engine.begin() as connection:
        await connection.run_sync(Base.metadata.create_all)
    sessions = async_sessionmaker(engine, expire_on_commit=False)
    return engine, sessions


async def _seed(sessions: async_sessionmaker[AsyncSession], sample: SampleItem) -> None:
    async with sessions() as session:
        session.add(
            AuctionRow(
                auction_id=sample.auction_id,
                item_name=sample.item_name,
                tier=sample.tier,
                starting_bid=1,
                highest_bid=0,
                bin=True,
                status="active",
                first_seen_at=NOW,
                last_seen_at=NOW,
                raw={"item_bytes": sample.encoded},
            )
        )
        await session.commit()


async def _seed_broken(sessions: async_sessionmaker[AsyncSession]) -> None:
    async with sessions() as session:
        session.add(
            AuctionRow(
                auction_id="broken-payload",
                item_name="Broken",
                tier="RARE",
                starting_bid=1,
                highest_bid=0,
                bin=True,
                status="active",
                first_seen_at=NOW,
                last_seen_at=NOW,
                raw={"item_bytes": "!!!not-base64!!!"},
            )
        )
        await session.commit()


def test_batch_normalizes_supported_categories_and_isolates_failures() -> None:
    async def scenario() -> None:
        engine, sessions = await _setup()
        try:
            for name in ("weapon", "pet", "armor"):
                await _seed(sessions, load_sample(name))
            await _seed_broken(sessions)

            repository = SqlNormalizerRepository(sessions)
            service = NormalizerService(repository, clock=lambda: NOW)
            summary = await service.run_batch(10)

            assert summary.processed == 4
            assert summary.stored == 4
            assert summary.failed == 1
            assert summary.remaining == 0
            assert summary.by_category == {
                "DUNGEON_WEAPON": 1,
                "PET": 1,
                "UNKNOWN": 2,
            }

            async with sessions() as session:
                rows = (await session.execute(select(ItemFeatureRow))).scalars().all()
                assert len(rows) == 4
                for row in rows:
                    assert len(row.feature_hash) == 32
                    assert row.normalizer_version == NORMALIZER_VERSION
                broken = next(row for row in rows if row.auction_id == "broken-payload")
                assert broken.error is not None
                assert broken.category == "UNKNOWN"
                assert broken.features["category"] == "UNKNOWN"

                weapon = next(row for row in rows if row.category == "DUNGEON_WEAPON")
                assert weapon.features["item_id"] == "HYPERION"
                assert weapon.features["stars"] == 5

            second = await service.run_batch(10)
            assert second.processed == 0
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_normalizer_version_change_reprocesses_existing_rows() -> None:
    async def scenario() -> None:
        engine, sessions = await _setup()
        try:
            await _seed(sessions, load_sample("pet"))
            repository = SqlNormalizerRepository(sessions)
            service = NormalizerService(repository, clock=lambda: NOW)

            first = await service.run_batch(10)
            assert first.processed == 1

            async with sessions() as session:
                row = await session.scalar(select(ItemFeatureRow))
                assert row is not None
                row.normalizer_version = "0"
                await session.commit()

            second = await service.run_batch(10)
            assert second.processed == 1
            assert second.remaining == 0
        finally:
            await engine.dispose()

    asyncio.run(scenario())
