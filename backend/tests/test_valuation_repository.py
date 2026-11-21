import asyncio
from datetime import UTC, datetime, timedelta

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)
from sqlalchemy.pool import StaticPool

from flipperino.models import AuctionRow, Base, ItemFeatureRow, SaleRow, ValuationRow
from flipperino.normalizer.categories import Category
from flipperino.normalizer.features import NORMALIZER_VERSION, ItemFeatures, compute_feature_hash
from flipperino.valuation.engine import build_valuation
from flipperino.valuation.repository import SqlValuationRepository
from flipperino.valuation.types import ComparableSale

NOW = datetime(2026, 11, 20, 12, 0, tzinfo=UTC)


def _features(
    item_id: str = "HYPERION",
    category: Category = Category.DUNGEON_WEAPON,
) -> ItemFeatures:
    return ItemFeatures(
        item_id=item_id,
        category=category,
        tier="MYTHIC",
        reforge="heroic",
        stars=5,
        enchantments={"sharpness": 5},
    )


async def _setup() -> tuple[AsyncEngine, SqlValuationRepository, async_sessionmaker[AsyncSession]]:
    engine = create_async_engine(
        "sqlite+aiosqlite://",
        poolclass=StaticPool,
        connect_args={"check_same_thread": False},
    )
    async with engine.begin() as connection:
        await connection.run_sync(Base.metadata.create_all)
    sessions = async_sessionmaker(engine, expire_on_commit=False)
    return engine, SqlValuationRepository(sessions), sessions


async def _seed(
    sessions: async_sessionmaker[AsyncSession],
    *,
    auction_id: str,
    features: ItemFeatures,
    sold_price: int,
    sold_at: datetime,
    first_seen_at: datetime,
    bin_sale: bool = True,
    version: str = NORMALIZER_VERSION,
) -> None:
    async with sessions() as session:
        session.add(
            AuctionRow(
                auction_id=auction_id,
                item_name="Heroic Hyperion",
                tier="MYTHIC",
                item_id=features.item_id,
                starting_bid=sold_price,
                highest_bid=sold_price,
                bin=bin_sale,
                status="sold",
                first_seen_at=first_seen_at,
                last_seen_at=sold_at,
                raw={"item_bytes": ""},
            )
        )
        session.add(
            ItemFeatureRow(
                auction_id=auction_id,
                item_id=features.item_id,
                category=features.category.value,
                tier=features.tier,
                feature_hash=compute_feature_hash(features),
                normalizer_version=version,
                features=features.model_dump(mode="json"),
                normalized_at=sold_at,
            )
        )
        session.add(
            SaleRow(
                auction_id=auction_id,
                seller_uuid="seller",
                buyer_uuid=f"buyer-{auction_id}",
                price=sold_price,
                bin=bin_sale,
                sold_at=sold_at,
            )
        )
        await session.commit()


async def _seed_active(
    sessions: async_sessionmaker[AsyncSession],
    *,
    auction_id: str,
    price: int,
    features: ItemFeatures,
    last_seen_at: datetime,
) -> None:
    async with sessions() as session:
        session.add(
            AuctionRow(
                auction_id=auction_id,
                item_name="Heroic Hyperion",
                tier=features.tier,
                item_id=features.item_id,
                starting_bid=price,
                highest_bid=0,
                bin=True,
                status="active",
                first_seen_at=NOW - timedelta(hours=1),
                last_seen_at=last_seen_at,
                end_time=NOW + timedelta(hours=1),
                raw={"item_bytes": ""},
            )
        )
        session.add(
            ItemFeatureRow(
                auction_id=auction_id,
                item_id=features.item_id,
                category=features.category.value,
                tier=features.tier,
                feature_hash=compute_feature_hash(features),
                normalizer_version=NORMALIZER_VERSION,
                features=features.model_dump(mode="json"),
                normalized_at=last_seen_at,
            )
        )
        await session.commit()


def test_market_ceiling_uses_next_fresh_identical_bin() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            features = _features()
            await _seed_active(
                sessions,
                auction_id="target",
                price=4_200_000,
                features=features,
                last_seen_at=NOW,
            )
            await _seed_active(
                sessions,
                auction_id="next",
                price=5_500_000,
                features=features,
                last_seen_at=NOW,
            )
            await _seed_active(
                sessions,
                auction_id="stale-cheaper",
                price=4_300_000,
                features=features,
                last_seen_at=NOW - timedelta(hours=1),
            )

            ceiling = await repository.find_market_ceiling(
                auction_id="target",
                feature_hash=compute_feature_hash(features),
                buy_price=4_200_000,
                as_of=NOW,
            )

            assert ceiling == 5_500_000
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_finds_only_eligible_comparables() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            base = _features()
            await _seed(
                sessions,
                auction_id="a",
                features=base,
                sold_price=5_500_000,
                sold_at=NOW - timedelta(hours=2),
                first_seen_at=NOW - timedelta(hours=5),
            )
            await _seed(
                sessions,
                auction_id="b",
                features=base,
                sold_price=5_000_000,
                sold_at=NOW - timedelta(hours=24),
                first_seen_at=NOW - timedelta(hours=30),
            )
            await _seed(
                sessions,
                auction_id="c",
                features=base,
                sold_price=6_000_000,
                sold_at=NOW - timedelta(hours=3),
                first_seen_at=NOW - timedelta(hours=4),
                bin_sale=False,
            )
            await _seed(
                sessions,
                auction_id="d",
                features=_features("TERMINATOR"),
                sold_price=7_000_000,
                sold_at=NOW - timedelta(hours=1),
                first_seen_at=NOW - timedelta(hours=2),
            )
            await _seed(
                sessions,
                auction_id="e",
                features=base,
                sold_price=5_200_000,
                sold_at=NOW - timedelta(hours=6),
                first_seen_at=NOW - timedelta(hours=8),
                version="0",
            )
            await _seed(
                sessions,
                auction_id="f",
                features=_features("ASPECT_OF_THE_END", Category.UNKNOWN),
                sold_price=1_000_000,
                sold_at=NOW - timedelta(hours=1),
                first_seen_at=NOW - timedelta(hours=2),
            )

            comparables = await repository.find_comparables(
                "HYPERION",
                as_of=NOW,
                window_hours=168,
                limit=100,
            )

            assert [sale.auction_id for sale in comparables] == ["a", "b"]
            assert comparables[0].sold_at.tzinfo is not None

            listing = await repository.find_listing("a")
            assert listing is not None
            assert listing.buy_price == 5_500_000
            assert listing.feature_hash == compute_feature_hash(base)
            assert listing.first_seen_at.tzinfo is not None

            targets = await repository.list_replay_targets()
            assert {target.auction_id for target in targets} == {"a", "b", "d"}
            assert await repository.count_replay_targets() == 3
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_store_valuation_upserts_by_auction() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            base = _features()
            await _seed(
                sessions,
                auction_id="a",
                features=base,
                sold_price=5_500_000,
                sold_at=NOW - timedelta(hours=2),
                first_seen_at=NOW - timedelta(hours=5),
            )
            await _seed(
                sessions,
                auction_id="b",
                features=base,
                sold_price=5_000_000,
                sold_at=NOW - timedelta(hours=24),
                first_seen_at=NOW - timedelta(hours=30),
            )

            listing = await repository.find_listing("a")
            assert listing is not None
            comparable = ComparableSale(
                auction_id="b",
                price=5_000_000,
                sold_at=NOW - timedelta(hours=24),
                buyer_uuid="buyer-b",
                seller_uuid="seller",
                feature_hash=compute_feature_hash(base),
                features=base,
            )
            valuation = build_valuation(listing, [comparable], as_of=NOW)

            await repository.store_valuation(valuation)
            await repository.store_valuation(valuation)

            async with sessions() as session:
                count = await session.scalar(select(func.count()).select_from(ValuationRow))
                row = await session.scalar(select(ValuationRow))
                assert count == 1
                assert row is not None
                assert row.auction_id == "a"
                assert row.resale_median == 5_000_000
                assert row.confidence == "low"
                assert row.risk_flags
                assert row.reasoning
                assert row.fees_in_game_verified is False
        finally:
            await engine.dispose()

    asyncio.run(scenario())
