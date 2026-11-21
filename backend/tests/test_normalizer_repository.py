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
from flipperino.normalizer.categories import Category
from flipperino.normalizer.features import NORMALIZER_VERSION, ItemFeatures, compute_feature_hash
from flipperino.normalizer.repository import FeatureRecord, SqlNormalizerRepository
from tests.fixtures_loader import SampleItem, load_sample

NOW = datetime(2026, 11, 20, 9, 0, tzinfo=UTC)


async def _setup() -> tuple[AsyncEngine, SqlNormalizerRepository, async_sessionmaker[AsyncSession]]:
    engine = create_async_engine(
        "sqlite+aiosqlite://",
        poolclass=StaticPool,
        connect_args={"check_same_thread": False},
    )
    async with engine.begin() as connection:
        await connection.run_sync(Base.metadata.create_all)
    sessions = async_sessionmaker(engine, expire_on_commit=False)
    return engine, SqlNormalizerRepository(sessions), sessions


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


def _record(auction_id: str, *, stars: int = 5) -> FeatureRecord:
    features = ItemFeatures(
        item_id="HYPERION",
        category=Category.DUNGEON_WEAPON,
        tier="MYTHIC",
        stars=stars,
    )
    return FeatureRecord(
        auction_id=auction_id,
        item_id=features.item_id,
        category=features.category.value,
        tier=features.tier,
        feature_hash=compute_feature_hash(features),
        features=features.model_dump(mode="json"),
        error=None,
    )


def test_pending_selection_and_versioned_reprocessing() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            sample = load_sample("weapon")
            await _seed(sessions, sample)

            assert await repository.count_pending() == 1
            pending = await repository.select_pending(10)
            assert [auction.auction_id for auction in pending] == [sample.auction_id]

            record = _record(sample.auction_id)
            assert await repository.store([record, record], normalized_at=NOW) == 1
            assert await repository.count_pending() == 0

            async with sessions() as session:
                row = await session.scalar(select(ItemFeatureRow))
                assert row is not None
                row.normalizer_version = "0"
                await session.commit()

            assert await repository.count_pending() == 1

            assert await repository.store([record], normalized_at=NOW) == 1
            assert await repository.count_pending() == 0
            async with sessions() as session:
                row = await session.scalar(select(ItemFeatureRow))
                assert row is not None
                assert row.normalizer_version == NORMALIZER_VERSION
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_store_updates_existing_record_in_place() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            sample = load_sample("weapon")
            await _seed(sessions, sample)

            await repository.store([_record(sample.auction_id, stars=5)], normalized_at=NOW)
            await repository.store([_record(sample.auction_id, stars=6)], normalized_at=NOW)

            async with sessions() as session:
                rows = (await session.execute(select(ItemFeatureRow))).scalars().all()
                assert len(rows) == 1
                assert rows[0].features["stars"] == 6
        finally:
            await engine.dispose()

    asyncio.run(scenario())
