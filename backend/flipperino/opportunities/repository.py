from collections.abc import Sequence
from datetime import UTC, datetime, timedelta
from typing import Any, Protocol

from sqlalchemy import func, or_, select
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from ..models import (
    AlertRow,
    AuctionRow,
    AuctionStatus,
    ItemFeatureRow,
    SaleRow,
    ValuationRow,
)
from ..normalizer.categories import Category
from ..normalizer.features import NORMALIZER_VERSION, ItemFeatures
from ..valuation.engine import WINDOW_HOURS
from ..valuation.types import Confidence, ListingSnapshot, RiskFlag
from .types import CandidateListing, Opportunity

MAX_LISTING_AGE_MINUTES = 10
MIN_COMPARABLES_FOR_OPPORTUNITY = 3


def _utc(value: datetime) -> datetime:
    return value if value.tzinfo is not None else value.replace(tzinfo=UTC)


class OpportunityRepository(Protocol):
    async def select_for_valuation(
        self,
        *,
        limit: int,
        ttl_cutoff: datetime,
        now: datetime,
    ) -> Sequence[CandidateListing]: ...

    async def load_active_opportunities(self, *, now: datetime) -> Sequence[Opportunity]: ...

    async def sync_alerts(
        self,
        opportunities: Sequence[Opportunity],
        *,
        updated_at: datetime,
    ) -> None: ...

    async def item_history(
        self,
        *,
        item_id: str,
        feature_hash: str,
        days: int,
        limit: int,
        now: datetime,
    ) -> dict[str, Any]: ...

    async def valuation_explanation(self, auction_id: str) -> dict[str, Any] | None: ...


class SqlOpportunityRepository:
    def __init__(self, sessions: async_sessionmaker[AsyncSession]) -> None:
        self._sessions = sessions

    @staticmethod
    def _market_floor(now: datetime) -> Any:
        """Lowest active BIN per exact feature hash.

        If another identical listing is cheaper, the target is not a deal: buying it would
        immediately be worse than the listing next to it. Stale listings are excluded so a failed
        collector cycle cannot fabricate opportunities.
        """

        fresh_cutoff = now - timedelta(minutes=MAX_LISTING_AGE_MINUTES)
        return (
            select(
                ItemFeatureRow.feature_hash.label("feature_hash"),
                func.min(AuctionRow.starting_bid).label("market_floor"),
            )
            .join(AuctionRow, AuctionRow.auction_id == ItemFeatureRow.auction_id)
            .where(
                AuctionRow.status == AuctionStatus.ACTIVE.value,
                AuctionRow.bin.is_(True),
                AuctionRow.end_time > now,
                AuctionRow.last_seen_at >= fresh_cutoff,
                ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
                ItemFeatureRow.category != Category.UNKNOWN.value,
            )
            .group_by(ItemFeatureRow.feature_hash)
            .subquery()
        )

    async def select_for_valuation(
        self,
        *,
        limit: int,
        ttl_cutoff: datetime,
        now: datetime,
    ) -> Sequence[CandidateListing]:
        fresh_cutoff = now - timedelta(minutes=MAX_LISTING_AGE_MINUTES)
        floor = self._market_floor(now)
        statement = (
            select(
                AuctionRow.auction_id,
                AuctionRow.item_name,
                AuctionRow.starting_bid,
                AuctionRow.end_time,
                AuctionRow.first_seen_at,
                AuctionRow.bin,
                ItemFeatureRow.feature_hash,
                ItemFeatureRow.features,
            )
            .join(ItemFeatureRow, ItemFeatureRow.auction_id == AuctionRow.auction_id)
            .join(floor, floor.c.feature_hash == ItemFeatureRow.feature_hash)
            .outerjoin(ValuationRow, ValuationRow.auction_id == AuctionRow.auction_id)
            .where(
                AuctionRow.status == AuctionStatus.ACTIVE.value,
                AuctionRow.bin.is_(True),
                AuctionRow.end_time.is_not(None),
                AuctionRow.end_time > now,
                AuctionRow.last_seen_at >= fresh_cutoff,
                AuctionRow.starting_bid > 0,
                AuctionRow.starting_bid <= floor.c.market_floor,
                ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
                ItemFeatureRow.category != Category.UNKNOWN.value,
                ItemFeatureRow.tier.is_not(None),
                or_(
                    ValuationRow.id.is_(None),
                    ValuationRow.as_of < ttl_cutoff,
                    ValuationRow.buy_price != AuctionRow.starting_bid,
                ),
            )
            .order_by(AuctionRow.end_time)
            .limit(limit)
        )

        async with self._sessions() as session:
            result = await session.execute(statement)
            return [
                CandidateListing(
                    listing=ListingSnapshot(
                        auction_id=row.auction_id,
                        item_name=row.item_name or "",
                        buy_price=row.starting_bid,
                        feature_hash=row.feature_hash,
                        features=ItemFeatures.model_validate(row.features),
                        first_seen_at=_utc(row.first_seen_at),
                        bin=row.bin,
                    ),
                    end_time=_utc(row.end_time),
                )
                for row in result
                if row.end_time is not None
            ]

    async def load_active_opportunities(self, *, now: datetime) -> Sequence[Opportunity]:
        fresh_cutoff = now - timedelta(minutes=MAX_LISTING_AGE_MINUTES)
        floor = self._market_floor(now)
        statement = (
            select(
                AuctionRow.auction_id,
                AuctionRow.item_name,
                AuctionRow.starting_bid,
                AuctionRow.end_time,
                ItemFeatureRow.item_id,
                ItemFeatureRow.category,
                ItemFeatureRow.tier,
                ItemFeatureRow.feature_hash,
                ValuationRow.as_of,
                ValuationRow.resale_low,
                ValuationRow.resale_median,
                ValuationRow.resale_high,
                ValuationRow.net_profit_median,
                ValuationRow.margin,
                ValuationRow.confidence,
                ValuationRow.expected_hold_hours,
                ValuationRow.risk_flags,
            )
            .join(ItemFeatureRow, ItemFeatureRow.auction_id == AuctionRow.auction_id)
            .join(floor, floor.c.feature_hash == ItemFeatureRow.feature_hash)
            .join(ValuationRow, ValuationRow.auction_id == AuctionRow.auction_id)
            .where(
                AuctionRow.status == AuctionStatus.ACTIVE.value,
                AuctionRow.bin.is_(True),
                AuctionRow.end_time.is_not(None),
                AuctionRow.end_time > now,
                AuctionRow.last_seen_at >= fresh_cutoff,
                AuctionRow.starting_bid > 0,
                AuctionRow.starting_bid <= floor.c.market_floor,
                ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
                ItemFeatureRow.category != Category.UNKNOWN.value,
                ItemFeatureRow.tier.is_not(None),
                ValuationRow.resale_low.is_not(None),
                ValuationRow.resale_median.is_not(None),
                ValuationRow.resale_high.is_not(None),
                ValuationRow.net_profit_median.is_not(None),
                ValuationRow.margin.is_not(None),
                ValuationRow.comparable_count >= MIN_COMPARABLES_FOR_OPPORTUNITY,
            )
        )

        async with self._sessions() as session:
            result = await session.execute(statement)
            opportunities: list[Opportunity] = []
            for row in result:
                end_time = row.end_time
                if end_time is None:
                    continue
                opportunities.append(
                    Opportunity(
                        id=f"opp_{row.auction_id}",
                        auction_id=row.auction_id,
                        item_id=row.item_id,
                        item_name=row.item_name or "",
                        tier=row.tier or "UNKNOWN",
                        category=Category(row.category),
                        feature_hash=row.feature_hash,
                        buy_price=row.starting_bid,
                        resale_low=row.resale_low,
                        resale_median=row.resale_median,
                        resale_high=row.resale_high,
                        net_profit=row.net_profit_median,
                        margin=row.margin,
                        confidence=Confidence(row.confidence),
                        expected_hold_hours=row.expected_hold_hours,
                        risk_flags=tuple(RiskFlag(flag) for flag in row.risk_flags),
                        ends_at=_utc(end_time),
                        updated_at=_utc(row.as_of),
                    )
                )
            return opportunities

    async def sync_alerts(
        self,
        opportunities: Sequence[Opportunity],
        *,
        updated_at: datetime,
    ) -> None:
        current_ids = {opportunity.auction_id for opportunity in opportunities}

        async with self._sessions() as session:
            result = await session.execute(select(AlertRow))
            existing = {row.auction_id: row for row in result.scalars()}

            for opportunity in opportunities:
                payload = opportunity.as_payload()
                risk_flags = [flag.value for flag in opportunity.risk_flags]
                row = existing.get(opportunity.auction_id)
                if row is None:
                    session.add(
                        AlertRow(
                            auction_id=opportunity.auction_id,
                            item_id=opportunity.item_id,
                            feature_hash=opportunity.feature_hash,
                            net_profit=opportunity.net_profit,
                            margin=opportunity.margin,
                            confidence=opportunity.confidence.value,
                            expected_hold_hours=opportunity.expected_hold_hours,
                            risk_flags=risk_flags,
                            payload=payload,
                            first_seen_at=updated_at,
                            updated_at=updated_at,
                            active=True,
                        )
                    )
                else:
                    row.net_profit = opportunity.net_profit
                    row.margin = opportunity.margin
                    row.confidence = opportunity.confidence.value
                    row.expected_hold_hours = opportunity.expected_hold_hours
                    row.risk_flags = risk_flags
                    row.payload = payload
                    row.updated_at = updated_at
                    row.active = True

            for auction_id, row in existing.items():
                if auction_id not in current_ids:
                    row.active = False

            await session.commit()

    async def item_history(
        self,
        *,
        item_id: str,
        feature_hash: str,
        days: int,
        limit: int,
        now: datetime,
    ) -> dict[str, Any]:
        cutoff = now - timedelta(days=days)
        statement = (
            select(
                SaleRow.price,
                SaleRow.sold_at,
                AuctionRow.starting_bid,
                ItemFeatureRow.feature_hash,
            )
            .join(AuctionRow, AuctionRow.auction_id == SaleRow.auction_id)
            .join(ItemFeatureRow, ItemFeatureRow.auction_id == SaleRow.auction_id)
            .where(
                SaleRow.bin.is_(True),
                SaleRow.sold_at >= cutoff,
                ItemFeatureRow.item_id == item_id.upper(),
                ItemFeatureRow.feature_hash == feature_hash,
                ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
            )
            .order_by(SaleRow.sold_at)
            .limit(limit)
        )

        async with self._sessions() as session:
            result = await session.execute(statement)
            points = []
            for row in result:
                point: dict[str, Any] = {
                    "soldAt": _utc(row.sold_at).isoformat(),
                    "salePrice": row.price,
                    "featureHash": row.feature_hash,
                }
                if row.starting_bid > 0:
                    point["buyPrice"] = row.starting_bid
                points.append(point)

            return {
                "itemId": item_id.upper(),
                "featureHash": feature_hash,
                "generatedAt": now.isoformat(),
                "points": points,
            }

    async def valuation_explanation(self, auction_id: str) -> dict[str, Any] | None:
        statement = (
            select(ValuationRow, AuctionRow, ItemFeatureRow)
            .join(AuctionRow, AuctionRow.auction_id == ValuationRow.auction_id)
            .join(ItemFeatureRow, ItemFeatureRow.auction_id == ValuationRow.auction_id)
            .where(ValuationRow.auction_id == auction_id)
        )

        async with self._sessions() as session:
            row = (await session.execute(statement)).first()
            if row is None:
                return None
            valuation, _, features = row
            if (
                valuation.resale_low is None
                or valuation.resale_median is None
                or valuation.resale_high is None
            ):
                return None

            return {
                "auctionId": valuation.auction_id,
                "itemId": features.item_id,
                "featureHash": valuation.feature_hash,
                "buyPrice": valuation.buy_price,
                "fees": {
                    "listing": valuation.listing_fee or 0,
                    "collection": valuation.collection_tax or 0,
                    "total": valuation.total_fees or 0,
                },
                "resale": {
                    "low": valuation.resale_low,
                    "median": valuation.resale_median,
                    "high": valuation.resale_high,
                },
                "comparables": {
                    "count": valuation.comparable_count,
                    "windowHours": WINDOW_HOURS,
                    "recencyWeighted": True,
                },
                "confidence": valuation.confidence,
                "warnings": list(valuation.risk_flags),
                "reasoning": list(valuation.reasoning),
                "modelVersion": valuation.model_version,
                "computedAt": _utc(valuation.as_of).isoformat(),
            }
