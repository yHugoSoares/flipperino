import logging
from collections import Counter
from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, datetime
from typing import Any

from .categories import Category
from .features import ItemFeatures, compute_feature_hash
from .nbt import DecodedItem, NormalizationError, decode_item_bytes
from .parser import normalize_item
from .repository import FeatureRecord, NormalizerRepository, PendingAuction

logger = logging.getLogger(__name__)


def utcnow() -> datetime:
    return datetime.now(UTC)


@dataclass(frozen=True, slots=True)
class BatchSummary:
    processed: int
    stored: int
    failed: int
    by_category: dict[str, int]
    remaining: int


class NormalizerService:
    """Normalize a bounded batch of auctions that have no current feature row."""

    def __init__(
        self,
        repository: NormalizerRepository,
        *,
        clock: Callable[[], datetime] = utcnow,
    ) -> None:
        self._repository = repository
        self._clock = clock

    async def run_batch(self, limit: int = 1000) -> BatchSummary:
        pending = await self._repository.select_pending(limit)
        if not pending:
            return BatchSummary(
                processed=0,
                stored=0,
                failed=0,
                by_category={},
                remaining=0,
            )

        records: list[FeatureRecord] = []
        by_category: Counter[str] = Counter()
        failed = 0

        for auction in pending:
            record, error = self._normalize_one(auction)
            records.append(record)
            by_category[record.category] += 1
            if error is not None:
                failed += 1

        stored = await self._repository.store(records, normalized_at=self._clock())
        remaining = await self._repository.count_pending()

        summary = BatchSummary(
            processed=len(pending),
            stored=stored,
            failed=failed,
            by_category=dict(sorted(by_category.items())),
            remaining=remaining,
        )
        logger.info(
            "normalizer batch: %s processed, %s failed, %s remaining (%s)",
            summary.processed,
            summary.failed,
            summary.remaining,
            summary.by_category,
        )
        return summary

    def _normalize_one(self, auction: PendingAuction) -> tuple[FeatureRecord, str | None]:
        decoded: DecodedItem | None = None
        try:
            decoded = decode_item_bytes(_item_bytes(auction.raw))
            features = normalize_item(
                decoded,
                tier=auction.tier,
                fallback_name=auction.item_name,
            )
        except Exception as exc:
            error = _summarize_error(exc)
            logger.debug("normalization failed for %s: %s", auction.auction_id, error)
            item_id = decoded.item_id if decoded is not None else ""
            features = ItemFeatures(
                item_id=item_id or "UNKNOWN",
                category=Category.UNKNOWN,
                tier=(auction.tier or "").strip().upper() or None,
            )
            return _record(auction.auction_id, features, error=error), error

        return _record(auction.auction_id, features), None


def _record(auction_id: str, features: ItemFeatures, error: str | None = None) -> FeatureRecord:
    return FeatureRecord(
        auction_id=auction_id,
        item_id=features.item_id,
        category=features.category.value,
        tier=features.tier,
        feature_hash=compute_feature_hash(features),
        features=features.model_dump(mode="json"),
        error=error,
    )


def _item_bytes(raw: dict[str, Any] | None) -> str:
    if not isinstance(raw, dict):
        raise NormalizationError("raw auction payload is missing")
    value = raw.get("item_bytes")
    if not isinstance(value, str):
        raise NormalizationError("item_bytes is not a string")
    return value


def _summarize_error(exc: Exception) -> str:
    message = str(exc).strip() or exc.__class__.__name__
    return f"{exc.__class__.__name__}: {message}"[:500]
