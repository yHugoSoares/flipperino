import asyncio
from datetime import UTC, datetime, timedelta

from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)
from sqlalchemy.pool import StaticPool

from flipperino.models import AuctionRow, Base, ItemFeatureRow, SaleRow
from flipperino.normalizer.categories import Category
from flipperino.normalizer.features import NORMALIZER_VERSION, ItemFeatures, compute_feature_hash
from flipperino.valuation.replay import ReplayService, summarize
from flipperino.valuation.repository import SqlValuationRepository
from flipperino.valuation.service import ValuationService
from flipperino.valuation.types import Confidence, ReplayPrediction

NOW = datetime(2026, 11, 20, 12, 0, tzinfo=UTC)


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
    sold_at: datetime,
    first_seen_at: datetime,
) -> None:
    features = _features()
    async with sessions() as session:
        session.add(
            AuctionRow(
                auction_id=auction_id,
                item_name="Heroic Hyperion",
                tier="MYTHIC",
                item_id=features.item_id,
                starting_bid=price,
                highest_bid=price,
                bin=True,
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
                normalizer_version=NORMALIZER_VERSION,
                features=features.model_dump(mode="json"),
                normalized_at=sold_at,
            )
        )
        session.add(
            SaleRow(
                auction_id=auction_id,
                seller_uuid="seller",
                buyer_uuid=f"buyer-{auction_id}",
                price=price,
                bin=True,
                sold_at=sold_at,
            )
        )
        await session.commit()


def test_replay_uses_only_prior_sales() -> None:
    async def scenario() -> None:
        engine, sessions = await _setup()
        try:
            await _seed(
                sessions,
                auction_id="old",
                price=5_000_000,
                sold_at=NOW - timedelta(hours=24),
                first_seen_at=NOW - timedelta(hours=30),
            )
            await _seed(
                sessions,
                auction_id="new",
                price=5_500_000,
                sold_at=NOW - timedelta(hours=1),
                first_seen_at=NOW - timedelta(hours=12),
            )

            repository = SqlValuationRepository(sessions)
            valuations = ValuationService(repository, clock=lambda: NOW)
            result = await ReplayService(repository, valuations).run()

            assert result.metrics.evaluated == 1
            assert result.metrics.skipped_no_comps == 1
            assert result.metrics.mae == 500_000
            assert result.metrics.range_coverage == 0.0
            assert result.metrics.mean_bias == -500_000
            assert result.metrics.mape is not None
            assert abs(result.metrics.mape - (500_000 / 5_500_000)) < 1e-9

            prediction = result.predictions[0]
            assert prediction.auction_id == "new"
            assert prediction.predicted_median == 5_000_000
            assert prediction.realized_price == 5_500_000
            assert prediction.confidence is Confidence.LOW
        finally:
            await engine.dispose()

    asyncio.run(scenario())


def _prediction(
    *,
    low: int,
    median: int,
    high: int,
    realized: int,
    confidence: Confidence,
) -> ReplayPrediction:
    return ReplayPrediction(
        auction_id="x",
        item_name="Heroic Hyperion",
        as_of=NOW,
        sold_at=NOW,
        buy_price=4_000_000,
        realized_price=realized,
        predicted_low=low,
        predicted_median=median,
        predicted_high=high,
        comparable_count=5,
        confidence=confidence,
        risk_flags=(),
    )


def test_summarize_reports_error_and_coverage() -> None:
    predictions = [
        _prediction(
            low=4_500_000,
            median=5_000_000,
            high=5_500_000,
            realized=5_200_000,
            confidence=Confidence.MED,
        ),
        _prediction(
            low=4_000_000,
            median=5_000_000,
            high=6_000_000,
            realized=7_000_000,
            confidence=Confidence.LOW,
        ),
    ]

    metrics = summarize(predictions, skipped_no_comps=3)

    assert metrics.evaluated == 2
    assert metrics.skipped_no_comps == 3
    assert metrics.mae == 1_100_000
    assert metrics.range_coverage == 0.5
    assert metrics.mean_bias == -1_100_000
    assert metrics.by_confidence["med"].count == 1
    assert metrics.by_confidence["low"].count == 1
    assert metrics.by_confidence["med"].range_coverage == 1.0
    assert metrics.by_confidence["low"].range_coverage == 0.0
