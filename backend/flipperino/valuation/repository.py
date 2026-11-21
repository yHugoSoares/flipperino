from collections.abc import Sequence
from datetime import UTC, datetime, timedelta
from typing import Protocol

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from ..models import AuctionRow, AuctionStatus, ItemFeatureRow, SaleRow, ValuationRow
from ..normalizer.categories import Category
from ..normalizer.features import NORMALIZER_VERSION, ItemFeatures
from .types import ComparableSale, ListingSnapshot, ReplayTarget, Valuation


def _utc(value: datetime) -> datetime:
    return value if value.tzinfo is not None else value.replace(tzinfo=UTC)


class ValuationRepository(Protocol):
    async def find_comparables(
        self,
        item_id: str,
        *,
        as_of: datetime,
        window_hours: int,
        limit: int,
    ) -> Sequence[ComparableSale]: ...

    async def find_listing(self, auction_id: str) -> ListingSnapshot | None: ...

    async def find_market_ceiling(
        self,
        *,
        auction_id: str,
        feature_hash: str,
        buy_price: int,
        as_of: datetime,
    ) -> int | None: ...

    async def store_valuation(
        self,
        valuation: Valuation,
        *,
        stored_at: datetime | None = None,
    ) -> None: ...

    async def list_replay_targets(
        self,
        *,
        limit: int = 0,
        offset: int = 0,
    ) -> Sequence[ReplayTarget]: ...

    async def count_replay_targets(self) -> int: ...


class SqlValuationRepository:
    def __init__(self, sessions: async_sessionmaker[AsyncSession]) -> None:
        self._sessions = sessions

    async def find_comparables(
        self,
        item_id: str,
        *,
        as_of: datetime,
        window_hours: int,
        limit: int,
    ) -> Sequence[ComparableSale]:
        cutoff = as_of - timedelta(hours=window_hours)
        async with self._sessions() as session:
            result = await session.execute(
                select(
                    SaleRow.auction_id,
                    SaleRow.price,
                    SaleRow.sold_at,
                    SaleRow.buyer_uuid,
                    SaleRow.seller_uuid,
                    ItemFeatureRow.feature_hash,
                    ItemFeatureRow.features,
                )
                .join(ItemFeatureRow, ItemFeatureRow.auction_id == SaleRow.auction_id)
                .where(
                    SaleRow.bin.is_(True),
                    SaleRow.sold_at < as_of,
                    SaleRow.sold_at >= cutoff,
                    ItemFeatureRow.item_id == item_id,
                    ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
                    ItemFeatureRow.category != Category.UNKNOWN.value,
                )
                .order_by(SaleRow.sold_at.desc())
                .limit(limit)
            )
            return [
                ComparableSale(
                    auction_id=row.auction_id,
                    price=row.price,
                    sold_at=_utc(row.sold_at),
                    buyer_uuid=row.buyer_uuid,
                    seller_uuid=row.seller_uuid,
                    feature_hash=row.feature_hash,
                    features=ItemFeatures.model_validate(row.features),
                )
                for row in result
            ]

    async def find_listing(self, auction_id: str) -> ListingSnapshot | None:
        async with self._sessions() as session:
            row = (
                await session.execute(
                    select(AuctionRow, ItemFeatureRow)
                    .join(ItemFeatureRow, ItemFeatureRow.auction_id == AuctionRow.auction_id)
                    .where(
                        AuctionRow.auction_id == auction_id,
                        ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
                        ItemFeatureRow.category != Category.UNKNOWN.value,
                    )
                )
            ).first()

            if row is None:
                return None
            auction, features = row
            return ListingSnapshot(
                auction_id=auction.auction_id,
                item_name=auction.item_name or "",
                buy_price=auction.starting_bid,
                feature_hash=features.feature_hash,
                features=ItemFeatures.model_validate(features.features),
                first_seen_at=_utc(auction.first_seen_at),
                bin=auction.bin,
            )

    async def find_market_ceiling(
        self,
        *,
        auction_id: str,
        feature_hash: str,
        buy_price: int,
        as_of: datetime,
    ) -> int | None:
        fresh_cutoff = as_of - timedelta(minutes=10)
        async with self._sessions() as session:
            value = await session.scalar(
                select(func.min(AuctionRow.starting_bid))
                .join(ItemFeatureRow, ItemFeatureRow.auction_id == AuctionRow.auction_id)
                .where(
                    AuctionRow.status == AuctionStatus.ACTIVE.value,
                    AuctionRow.bin.is_(True),
                    AuctionRow.end_time > as_of,
                    AuctionRow.last_seen_at >= fresh_cutoff,
                    AuctionRow.auction_id != auction_id,
                    AuctionRow.starting_bid >= buy_price,
                    ItemFeatureRow.feature_hash == feature_hash,
                    ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
                )
            )
            return int(value) if value is not None else None

    async def store_valuation(
        self,
        valuation: Valuation,
        *,
        stored_at: datetime | None = None,
    ) -> None:
        estimate = valuation.estimate
        fees = valuation.fees
        values = {
            "item_id": valuation.item_id,
            "feature_hash": valuation.feature_hash,
            "model_version": valuation.model_version,
            "as_of": valuation.as_of,
            "buy_price": valuation.buy_price,
            "resale_low": estimate.low if estimate else None,
            "resale_median": estimate.median if estimate else None,
            "resale_high": estimate.high if estimate else None,
            "market_ceiling": valuation.market_ceiling,
            "listing_fee": fees.listing if fees else None,
            "collection_tax": fees.collection if fees else None,
            "total_fees": fees.total if fees else None,
            "net_profit_low": valuation.net_profit_low,
            "net_profit_median": valuation.net_profit_median,
            "net_profit_high": valuation.net_profit_high,
            "margin": valuation.margin,
            "confidence": valuation.confidence.value,
            "expected_hold_hours": valuation.expected_hold_hours,
            "comparable_count": estimate.comparable_count if estimate else 0,
            "exact_count": estimate.exact_count if estimate else 0,
            "effective_sample_size": estimate.effective_sample_size if estimate else 0.0,
            "average_similarity": estimate.average_similarity if estimate else 0.0,
            "newest_comparable_at": estimate.newest_comparable_at if estimate else None,
            "risk_flags": [flag.value for flag in valuation.risk_flags],
            "reasoning": list(valuation.reasoning),
            "fee_schedule_date": valuation.fee_schedule_effective_from,
            "fees_in_game_verified": valuation.fees_in_game_verified,
            "created_at": stored_at or datetime.now(UTC),
        }

        async with self._sessions() as session:
            row = await session.scalar(
                select(ValuationRow).where(ValuationRow.auction_id == valuation.auction_id)
            )
            if row is None:
                session.add(ValuationRow(auction_id=valuation.auction_id, **values))
            else:
                for field, value in values.items():
                    setattr(row, field, value)
            await session.commit()

    async def list_replay_targets(
        self,
        *,
        limit: int = 0,
        offset: int = 0,
    ) -> Sequence[ReplayTarget]:
        statement = (
            select(
                SaleRow.auction_id,
                SaleRow.price,
                SaleRow.sold_at,
                AuctionRow.item_name,
                AuctionRow.starting_bid,
                AuctionRow.first_seen_at,
                ItemFeatureRow.feature_hash,
                ItemFeatureRow.features,
            )
            .join(AuctionRow, AuctionRow.auction_id == SaleRow.auction_id)
            .join(ItemFeatureRow, ItemFeatureRow.auction_id == SaleRow.auction_id)
            .where(
                SaleRow.bin.is_(True),
                AuctionRow.first_seen_at < SaleRow.sold_at,
                AuctionRow.starting_bid > 0,
                ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
                ItemFeatureRow.category != Category.UNKNOWN.value,
            )
            .order_by(SaleRow.sold_at)
        )
        if limit > 0:
            statement = statement.limit(limit)
        if offset > 0:
            statement = statement.offset(offset)

        async with self._sessions() as session:
            result = await session.execute(statement)
            return [
                ReplayTarget(
                    auction_id=row.auction_id,
                    item_name=row.item_name or "",
                    buy_price=row.starting_bid,
                    realized_price=row.price,
                    sold_at=_utc(row.sold_at),
                    first_seen_at=_utc(row.first_seen_at),
                    feature_hash=row.feature_hash,
                    features=ItemFeatures.model_validate(row.features),
                )
                for row in result
            ]

    async def count_replay_targets(self) -> int:
        async with self._sessions() as session:
            total = await session.scalar(
                select(func.count())
                .select_from(SaleRow)
                .join(AuctionRow, AuctionRow.auction_id == SaleRow.auction_id)
                .join(ItemFeatureRow, ItemFeatureRow.auction_id == SaleRow.auction_id)
                .where(
                    SaleRow.bin.is_(True),
                    AuctionRow.first_seen_at < SaleRow.sold_at,
                    AuctionRow.starting_bid > 0,
                    ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
                    ItemFeatureRow.category != Category.UNKNOWN.value,
                )
            )
            return int(total or 0)
