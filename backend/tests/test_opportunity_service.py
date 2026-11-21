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

from flipperino.models import (
    AlertRow,
    AuctionRow,
    Base,
    ItemFeatureRow,
    SaleRow,
    ValuationRow,
)
from flipperino.normalizer.categories import Category
from flipperino.normalizer.features import NORMALIZER_VERSION, ItemFeatures, compute_feature_hash
from flipperino.opportunities.filters import OpportunityFilters
from flipperino.opportunities.hub import OpportunityHub
from flipperino.opportunities.repository import SqlOpportunityRepository
from flipperino.opportunities.service import OpportunityService
from flipperino.valuation.repository import SqlValuationRepository
from flipperino.valuation.service import ValuationService

NOW = datetime(2026, 11, 21, 12, 0, tzinfo=UTC)


def _features() -> ItemFeatures:
    return ItemFeatures(
        item_id="HYPERION",
        category=Category.DUNGEON_WEAPON,
        tier="MYTHIC",
        reforge="heroic",
        stars=5,
        enchantments={"sharpness": 5},
    )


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


async def _seed(
    sessions: async_sessionmaker[AsyncSession],
    *,
    auction_id: str,
    price: int,
    status: str,
    end_time: datetime,
    first_seen_at: datetime,
    sold_at: datetime | None = None,
) -> None:
    features = _features()
    feature_hash = compute_feature_hash(features)
    async with sessions() as session:
        session.add(
            AuctionRow(
                auction_id=auction_id,
                item_name="Heroic Hyperion",
                tier="MYTHIC",
                item_id="HYPERION",
                starting_bid=price,
                highest_bid=0,
                bin=True,
                status=status,
                first_seen_at=first_seen_at,
                last_seen_at=NOW,
                end_time=end_time,
                raw={"item_bytes": ""},
            )
        )
        session.add(
            ItemFeatureRow(
                auction_id=auction_id,
                item_id="HYPERION",
                category="DUNGEON_WEAPON",
                tier="MYTHIC",
                feature_hash=feature_hash,
                normalizer_version=NORMALIZER_VERSION,
                features=features.model_dump(mode="json"),
                normalized_at=NOW,
            )
        )
        if sold_at is not None:
            session.add(
                SaleRow(
                    auction_id=auction_id,
                    seller_uuid="seller",
                    buyer_uuid="buyer",
                    price=price,
                    bin=True,
                    sold_at=sold_at,
                )
            )
        await session.commit()


def test_refresh_values_candidate_persists_alert_and_publishes() -> None:
    async def scenario() -> None:
        engine, sessions = await _setup()
        try:
            await _seed(
                sessions,
                auction_id="target",
                price=4_200_000,
                status="active",
                end_time=NOW + timedelta(hours=6),
                first_seen_at=NOW - timedelta(hours=1),
            )
            await _seed(
                sessions,
                auction_id="comparable-1",
                price=5_000_000,
                status="sold",
                end_time=NOW - timedelta(hours=12),
                first_seen_at=NOW - timedelta(hours=30),
                sold_at=NOW - timedelta(hours=12),
            )
            await _seed(
                sessions,
                auction_id="comparable-2",
                price=5_100_000,
                status="sold",
                end_time=NOW - timedelta(hours=12),
                first_seen_at=NOW - timedelta(hours=30),
                sold_at=NOW - timedelta(hours=12),
            )
            await _seed(
                sessions,
                auction_id="comparable-3",
                price=5_200_000,
                status="sold",
                end_time=NOW - timedelta(hours=12),
                first_seen_at=NOW - timedelta(hours=30),
                sold_at=NOW - timedelta(hours=12),
            )
            await _seed(
                sessions,
                auction_id="comparable-4",
                price=5_300_000,
                status="sold",
                end_time=NOW - timedelta(hours=12),
                first_seen_at=NOW - timedelta(hours=30),
                sold_at=NOW - timedelta(hours=12),
            )

            valuation_repository = SqlValuationRepository(sessions)
            valuations = ValuationService(valuation_repository, clock=lambda: NOW)
            hub = OpportunityHub()
            opportunity_repository = SqlOpportunityRepository(sessions)
            service = OpportunityService(
                opportunity_repository,
                valuations,
                hub=hub,
                ttl_minutes=10,
                valuation_limit=10,
                publish_limit=10,
                clock=lambda: NOW,
            )

            summary = await service.refresh(now=NOW)

            assert summary.candidates == 1
            assert summary.valued == 1
            assert summary.skipped == 0
            assert summary.ranked == 1
            assert summary.published == 1

            snapshot = hub.snapshot(OpportunityFilters())
            assert len(snapshot) == 1
            assert snapshot[0].auction_id == "target"
            assert snapshot[0].net_profit > 0

            async with sessions() as session:
                valuations_count = await session.scalar(
                    select(func.count()).select_from(ValuationRow)
                )
                alerts_count = await session.scalar(select(func.count()).select_from(AlertRow))
                assert valuations_count == 1
                assert alerts_count == 1

            candidates = await opportunity_repository.select_for_valuation(
                limit=10,
                ttl_cutoff=NOW - timedelta(minutes=10),
                now=NOW,
            )
            assert candidates == []
        finally:
            await engine.dispose()

    asyncio.run(scenario())
