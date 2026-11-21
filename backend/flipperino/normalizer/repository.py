from collections.abc import Iterable, Iterator, Sequence
from dataclasses import dataclass
from datetime import datetime
from typing import Any, Protocol

from sqlalchemy import and_, func, select
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from ..models import AuctionRow, ItemFeatureRow
from .features import NORMALIZER_VERSION


@dataclass(frozen=True, slots=True)
class PendingAuction:
    auction_id: str
    item_name: str
    tier: str | None
    raw: dict[str, Any] | None


@dataclass(frozen=True, slots=True)
class FeatureRecord:
    auction_id: str
    item_id: str
    category: str
    tier: str | None
    feature_hash: str
    features: dict[str, Any]
    error: str | None


class NormalizerRepository(Protocol):
    async def select_pending(self, limit: int) -> Sequence[PendingAuction]: ...

    async def count_pending(self) -> int: ...

    async def store(
        self,
        records: Sequence[FeatureRecord],
        *,
        normalized_at: datetime,
    ) -> int: ...


def _chunks(values: Iterable[str], size: int) -> Iterator[list[str]]:
    batch: list[str] = []
    for value in values:
        batch.append(value)
        if len(batch) == size:
            yield batch
            batch = []
    if batch:
        yield batch


class SqlNormalizerRepository:
    def __init__(self, sessions: async_sessionmaker[AsyncSession]) -> None:
        self._sessions = sessions

    @staticmethod
    def _join_condition() -> Any:
        return and_(
            ItemFeatureRow.auction_id == AuctionRow.auction_id,
            ItemFeatureRow.normalizer_version == NORMALIZER_VERSION,
        )

    async def select_pending(self, limit: int) -> Sequence[PendingAuction]:
        async with self._sessions() as session:
            result = await session.execute(
                select(
                    AuctionRow.auction_id,
                    AuctionRow.item_name,
                    AuctionRow.tier,
                    AuctionRow.raw,
                )
                .outerjoin(ItemFeatureRow, self._join_condition())
                .where(ItemFeatureRow.id.is_(None))
                .order_by(AuctionRow.first_seen_at, AuctionRow.auction_id)
                .limit(limit)
            )
            return [
                PendingAuction(
                    auction_id=row.auction_id,
                    item_name=row.item_name or "",
                    tier=row.tier,
                    raw=row.raw,
                )
                for row in result
            ]

    async def count_pending(self) -> int:
        async with self._sessions() as session:
            total = await session.scalar(
                select(func.count())
                .select_from(AuctionRow)
                .outerjoin(ItemFeatureRow, self._join_condition())
                .where(ItemFeatureRow.id.is_(None))
            )
            return int(total or 0)

    async def store(
        self,
        records: Sequence[FeatureRecord],
        *,
        normalized_at: datetime,
    ) -> int:
        if not records:
            return 0

        async with self._sessions() as session:
            existing: dict[str, ItemFeatureRow] = {}
            for chunk in _chunks((record.auction_id for record in records), 500):
                result = await session.execute(
                    select(ItemFeatureRow).where(ItemFeatureRow.auction_id.in_(chunk))
                )
                existing.update({row.auction_id: row for row in result.scalars()})

            seen: set[str] = set()
            stored = 0
            for record in records:
                if record.auction_id in seen:
                    continue
                seen.add(record.auction_id)
                row = existing.get(record.auction_id)
                if row is None:
                    session.add(
                        ItemFeatureRow(
                            auction_id=record.auction_id,
                            item_id=record.item_id,
                            category=record.category,
                            tier=record.tier,
                            feature_hash=record.feature_hash,
                            normalizer_version=NORMALIZER_VERSION,
                            features=record.features,
                            error=record.error,
                            normalized_at=normalized_at,
                        )
                    )
                else:
                    row.item_id = record.item_id
                    row.category = record.category
                    row.tier = record.tier
                    row.feature_hash = record.feature_hash
                    row.normalizer_version = NORMALIZER_VERSION
                    row.features = record.features
                    row.error = record.error
                    row.normalized_at = normalized_at
                stored += 1

            await session.commit()
            return stored
