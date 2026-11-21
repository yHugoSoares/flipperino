import asyncio
from datetime import UTC, date, datetime, timedelta

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)
from sqlalchemy.pool import StaticPool

from flipperino.maintenance.service import CleanupService
from flipperino.models import (
    AlertRow,
    AuctionRow,
    Base,
    ItemFeatureRow,
    SaleRow,
    SnapshotRunRow,
    ValuationRow,
)
from flipperino.normalizer.features import NORMALIZER_VERSION

NOW = datetime(2026, 11, 21, 12, 0, tzinfo=UTC)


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


async def _seed_auction(
    sessions: async_sessionmaker[AsyncSession],
    auction_id: str,
    *,
    status: str,
    last_seen_at: datetime,
    sold_at: datetime | None = None,
) -> None:
    async with sessions() as session:
        session.add(
            AuctionRow(
                auction_id=auction_id,
                item_name="Heroic Hyperion",
                tier="MYTHIC",
                item_id="HYPERION",
                starting_bid=4_200_000,
                highest_bid=0,
                bin=True,
                status=status,
                first_seen_at=last_seen_at - timedelta(hours=1),
                last_seen_at=last_seen_at,
                raw={"item_bytes": ""},
            )
        )
        session.add(
            ItemFeatureRow(
                auction_id=auction_id,
                item_id="HYPERION",
                category="DUNGEON_WEAPON",
                tier="MYTHIC",
                feature_hash="9f2c4a7d1e5b8c30",
                normalizer_version=NORMALIZER_VERSION,
                features={"item_id": "HYPERION"},
                normalized_at=last_seen_at,
            )
        )
        session.add(
            ValuationRow(
                auction_id=auction_id,
                item_id="HYPERION",
                feature_hash="9f2c4a7d1e5b8c30",
                model_version="valuation-v1",
                as_of=last_seen_at,
                buy_price=4_200_000,
                resale_low=5_100_000,
                resale_median=5_600_000,
                resale_high=6_100_000,
                listing_fee=56_000,
                collection_tax=56_000,
                total_fees=112_000,
                net_profit_low=800_000,
                net_profit_median=1_288_000,
                net_profit_high=1_800_000,
                margin=0.3,
                confidence="high",
                expected_hold_hours=12.0,
                comparable_count=10,
                exact_count=10,
                effective_sample_size=9.0,
                average_similarity=1.0,
                newest_comparable_at=last_seen_at,
                risk_flags=[],
                reasoning=[],
                fee_schedule_date=date(2026, 11, 20),
                fees_in_game_verified=False,
                created_at=last_seen_at,
            )
        )
        session.add(
            AlertRow(
                auction_id=auction_id,
                item_id="HYPERION",
                feature_hash="9f2c4a7d1e5b8c30",
                net_profit=1_288_000,
                margin=0.3,
                confidence="high",
                expected_hold_hours=12.0,
                risk_flags=[],
                payload={"id": f"opp_{auction_id}"},
                first_seen_at=last_seen_at,
                updated_at=last_seen_at,
                active=True,
            )
        )
        if sold_at is not None:
            session.add(
                SaleRow(
                    auction_id=auction_id,
                    seller_uuid="seller",
                    buyer_uuid="buyer",
                    price=5_600_000,
                    bin=True,
                    sold_at=sold_at,
                )
            )
        await session.commit()


async def _seed_run(sessions: async_sessionmaker[AsyncSession], started_at: datetime) -> None:
    async with sessions() as session:
        session.add(
            SnapshotRunRow(
                started_at=started_at,
                finished_at=started_at,
                status="completed",
                pages_fetched=1,
                auctions_seen=1,
                new_count=1,
                active_count=0,
                sold_count=1,
                expired_count=0,
                unknown_sales=0,
            )
        )
        await session.commit()


def test_cleanup_deletes_only_expired_inactive_data() -> None:
    async def scenario() -> None:
        engine, sessions = await _setup()
        try:
            await _seed_auction(
                sessions,
                "old",
                status="sold",
                last_seen_at=NOW - timedelta(days=40),
                sold_at=NOW - timedelta(days=40),
            )
            await _seed_auction(
                sessions,
                "new",
                status="sold",
                last_seen_at=NOW - timedelta(days=1),
                sold_at=NOW - timedelta(days=1),
            )
            await _seed_auction(
                sessions,
                "expired",
                status="expired",
                last_seen_at=NOW - timedelta(days=40),
            )
            await _seed_auction(
                sessions,
                "active-old",
                status="active",
                last_seen_at=NOW - timedelta(days=40),
            )
            await _seed_run(sessions, NOW - timedelta(days=40))
            await _seed_run(sessions, NOW - timedelta(days=1))

            summary = await CleanupService(sessions, clock=lambda: NOW).run(30)

            assert summary.sales_deleted == 1
            assert summary.auctions_deleted == 2
            assert summary.features_deleted == 2
            assert summary.valuations_deleted == 2
            assert summary.alerts_deleted == 2
            assert summary.snapshot_runs_deleted == 1

            async with sessions() as session:
                auction_ids = set(
                    (await session.execute(select(AuctionRow.auction_id))).scalars()
                )
                assert auction_ids == {"new", "active-old"}
                sales = await session.scalar(select(func.count()).select_from(SaleRow))
                features = await session.scalar(select(func.count()).select_from(ItemFeatureRow))
                valuations = await session.scalar(
                    select(func.count()).select_from(ValuationRow)
                )
                alerts = await session.scalar(select(func.count()).select_from(AlertRow))
                runs = await session.scalar(select(func.count()).select_from(SnapshotRunRow))
                assert sales == 1
                assert features == 2
                assert valuations == 2
                assert alerts == 2
                assert runs == 1
        finally:
            await engine.dispose()

    asyncio.run(scenario())
