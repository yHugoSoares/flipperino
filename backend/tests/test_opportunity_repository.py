import asyncio
from datetime import UTC, date, datetime, timedelta

from sqlalchemy import select
from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)
from sqlalchemy.pool import StaticPool

from flipperino.models import (
    AlertRow,
    AuctionRow,
    Base,
    ItemFeatureRow,
    SaleRow,
    ValuationRow,
)
from flipperino.normalizer.categories import Category
from flipperino.normalizer.features import NORMALIZER_VERSION, ItemFeatures
from flipperino.opportunities.repository import SqlOpportunityRepository

NOW = datetime(2026, 11, 21, 12, 0, tzinfo=UTC)
FEATURE_HASH = "9f2c4a7d1e5b8c30"


def _features(
    item_id: str = "HYPERION",
    category: Category = Category.DUNGEON_WEAPON,
    tier: str | None = "MYTHIC",
) -> ItemFeatures:
    return ItemFeatures(
        item_id=item_id,
        category=category,
        tier=tier,
        reforge="heroic",
        stars=5,
        enchantments={"sharpness": 5},
    )


async def _setup() -> tuple[
    AsyncEngine,
    SqlOpportunityRepository,
    async_sessionmaker[AsyncSession],
]:
    engine = create_async_engine(
        "sqlite+aiosqlite://",
        poolclass=StaticPool,
        connect_args={"check_same_thread": False},
    )
    async with engine.begin() as connection:
        await connection.run_sync(Base.metadata.create_all)
    sessions = async_sessionmaker(engine, expire_on_commit=False)
    return engine, SqlOpportunityRepository(sessions), sessions


async def _seed_auction(
    sessions: async_sessionmaker[AsyncSession],
    auction_id: str,
    *,
    features: ItemFeatures | None = None,
    buy_price: int = 4_200_000,
    end_time: datetime | None = None,
    status: str = "active",
    bin_listing: bool = True,
    version: str = NORMALIZER_VERSION,
    last_seen_at: datetime | None = None,
) -> ItemFeatures:
    chosen = features or _features()
    resolved_end = end_time or (NOW + timedelta(hours=6))
    resolved_seen = last_seen_at or NOW
    async with sessions() as session:
        session.add(
            AuctionRow(
                auction_id=auction_id,
                item_name="Heroic Hyperion",
                tier=chosen.tier,
                item_id=chosen.item_id,
                starting_bid=buy_price,
                highest_bid=0,
                bin=bin_listing,
                status=status,
                first_seen_at=NOW - timedelta(hours=1),
                last_seen_at=resolved_seen,
                end_time=resolved_end,
                raw={"item_bytes": ""},
            )
        )
        session.add(
            ItemFeatureRow(
                auction_id=auction_id,
                item_id=chosen.item_id,
                category=chosen.category.value,
                tier=chosen.tier,
                feature_hash=FEATURE_HASH,
                normalizer_version=version,
                features=chosen.model_dump(mode="json"),
                normalized_at=NOW,
            )
        )
        await session.commit()
    return chosen


async def _add_valuation(
    sessions: async_sessionmaker[AsyncSession],
    auction_id: str,
    *,
    as_of: datetime = NOW,
    buy_price: int = 4_200_000,
    net_profit: int = 1_300_000,
    with_estimate: bool = True,
    comparable_count: int = 20,
) -> None:
    async with sessions() as session:
        session.add(
            ValuationRow(
                auction_id=auction_id,
                item_id="HYPERION",
                feature_hash=FEATURE_HASH,
                model_version="valuation-v1",
                as_of=as_of,
                buy_price=buy_price,
                resale_low=5_100_000 if with_estimate else None,
                resale_median=5_600_000 if with_estimate else None,
                resale_high=6_100_000 if with_estimate else None,
                listing_fee=56_000 if with_estimate else None,
                collection_tax=56_000 if with_estimate else None,
                total_fees=112_000 if with_estimate else None,
                net_profit_low=800_000 if with_estimate else None,
                net_profit_median=net_profit if with_estimate else None,
                net_profit_high=1_800_000 if with_estimate else None,
                margin=0.31 if with_estimate else None,
                confidence="high",
                expected_hold_hours=12.0,
                comparable_count=comparable_count,
                exact_count=20,
                effective_sample_size=18.0,
                average_similarity=1.0,
                newest_comparable_at=NOW - timedelta(hours=1),
                risk_flags=[],
                reasoning=["20 comparable sales"],
                fee_schedule_date=date(2026, 11, 20),
                fees_in_game_verified=False,
                created_at=NOW,
            )
        )
        await session.commit()


async def _add_sale(
    sessions: async_sessionmaker[AsyncSession],
    auction_id: str,
    *,
    price: int,
    sold_at: datetime,
    bin_sale: bool = True,
) -> None:
    async with sessions() as session:
        session.add(
            SaleRow(
                auction_id=auction_id,
                seller_uuid="seller",
                buyer_uuid="buyer",
                price=price,
                bin=bin_sale,
                sold_at=sold_at,
            )
        )
        await session.commit()


def test_selects_only_stale_or_missing_valuations() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            await _seed_auction(sessions, "missing")
            await _seed_auction(sessions, "fresh")
            await _add_valuation(sessions, "fresh", as_of=NOW - timedelta(minutes=1))
            await _seed_auction(sessions, "stale")
            await _add_valuation(sessions, "stale", as_of=NOW - timedelta(hours=1))
            await _seed_auction(sessions, "repriced")
            await _add_valuation(sessions, "repriced", buy_price=3_000_000)
            await _seed_auction(sessions, "sold", status="sold")
            await _seed_auction(sessions, "auction", bin_listing=False)
            await _seed_auction(
                sessions,
                "unknown",
                features=_features("ASPECT_OF_THE_END", Category.UNKNOWN),
            )

            candidates = await repository.select_for_valuation(
                limit=20,
                ttl_cutoff=NOW - timedelta(minutes=10),
                now=NOW,
            )

            assert {candidate.listing.auction_id for candidate in candidates} == {
                "missing",
                "stale",
                "repriced",
            }
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_loads_active_opportunities_and_syncs_alerts() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            await _seed_auction(sessions, "a")
            await _add_valuation(sessions, "a", net_profit=2_000_000)
            await _seed_auction(sessions, "b")
            await _add_valuation(sessions, "b", net_profit=1_000_000)
            await _seed_auction(sessions, "sold", status="sold")
            await _add_valuation(sessions, "sold")
            await _seed_auction(sessions, "no-estimate")
            await _add_valuation(sessions, "no-estimate", with_estimate=False)

            opportunities = await repository.load_active_opportunities(now=NOW)
            assert {item.auction_id for item in opportunities} == {"a", "b"}
            assert all(item.net_profit > 0 for item in opportunities)

            await repository.sync_alerts(opportunities, updated_at=NOW)
            await repository.sync_alerts([opportunities[0]], updated_at=NOW + timedelta(hours=1))

            async with sessions() as session:
                rows = (await session.execute(select(AlertRow))).scalars().all()
                active = [row for row in rows if row.active]
                assert len(rows) == 2
                assert len(active) == 1
                assert active[0].auction_id == opportunities[0].auction_id
                assert active[0].first_seen_at is not None
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_single_comparable_is_not_an_opportunity() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            await _seed_auction(sessions, "a")
            await _add_valuation(sessions, "a", comparable_count=1)

            opportunities = await repository.load_active_opportunities(now=NOW)

            assert opportunities == []
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_requires_cheapest_identical_listing_and_fresh_data() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            await _seed_auction(sessions, "cheap", buy_price=66_800_000)
            await _seed_auction(sessions, "expensive", buy_price=67_000_000)
            await _seed_auction(
                sessions,
                "stale",
                buy_price=1_000_000,
                last_seen_at=NOW - timedelta(hours=1),
            )

            candidates = await repository.select_for_valuation(
                limit=20,
                ttl_cutoff=NOW - timedelta(minutes=10),
                now=NOW,
            )
            assert {candidate.listing.auction_id for candidate in candidates} == {"cheap"}

            await _add_valuation(sessions, "cheap", buy_price=66_800_000)
            await _add_valuation(sessions, "expensive", buy_price=67_000_000)
            await _add_valuation(sessions, "stale", buy_price=1_000_000)

            opportunities = await repository.load_active_opportunities(now=NOW)
            assert [item.auction_id for item in opportunities] == ["cheap"]
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def test_item_history_and_explanation() -> None:
    async def scenario() -> None:
        engine, repository, sessions = await _setup()
        try:
            await _seed_auction(sessions, "a")
            await _add_valuation(sessions, "a")
            await _add_sale(sessions, "a", price=5_500_000, sold_at=NOW - timedelta(hours=2))
            await _seed_auction(sessions, "b")
            await _add_sale(sessions, "b", price=5_000_000, sold_at=NOW - timedelta(hours=4))
            await _seed_auction(sessions, "c")
            await _add_sale(
                sessions,
                "c",
                price=9_000_000,
                sold_at=NOW - timedelta(hours=6),
                bin_sale=False,
            )

            history = await repository.item_history(
                item_id="HYPERION",
                feature_hash=FEATURE_HASH,
                days=30,
                limit=100,
                now=NOW,
            )
            assert len(history["points"]) == 2
            assert history["points"][0]["salePrice"] == 5_000_000
            assert history["points"][1]["salePrice"] == 5_500_000

            explanation = await repository.valuation_explanation("a")
            assert explanation is not None
            assert explanation["resale"]["median"] == 5_600_000
            assert explanation["fees"]["total"] == 112_000
            assert explanation["comparables"]["recencyWeighted"] is True
            assert explanation["modelVersion"] == "valuation-v1"

            assert await repository.valuation_explanation("missing") is None
        finally:
            await engine.dispose()

    asyncio.run(scenario())
