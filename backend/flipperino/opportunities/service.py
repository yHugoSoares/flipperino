import logging
from collections.abc import Callable
from datetime import UTC, datetime, timedelta
from typing import Any

from ..valuation.service import ValuationService
from ..valuation.types import Confidence
from .filters import OpportunityFilters, rank_opportunities
from .hub import OpportunityHub
from .repository import OpportunityRepository
from .types import Opportunity, RefreshSummary

logger = logging.getLogger(__name__)


def utcnow() -> datetime:
    return datetime.now(UTC)


class OpportunityService:
    """Values stale candidates, ranks cached valuations, persists alerts, and publishes updates."""

    def __init__(
        self,
        repository: OpportunityRepository,
        valuations: ValuationService,
        *,
        hub: OpportunityHub | None = None,
        ttl_minutes: int = 10,
        valuation_limit: int = 2000,
        publish_limit: int = 200,
        clock: Callable[[], datetime] = utcnow,
    ) -> None:
        self._repository = repository
        self._valuations = valuations
        self._hub = hub
        self._ttl_minutes = ttl_minutes
        self._valuation_limit = valuation_limit
        self._publish_limit = publish_limit
        self._clock = clock

    async def rank(
        self,
        filters: OpportunityFilters | None = None,
        *,
        now: datetime | None = None,
    ) -> list[Opportunity]:
        moment = now or self._clock()
        opportunities = await self._repository.load_active_opportunities(now=moment)
        return rank_opportunities(opportunities, filters or OpportunityFilters())

    async def item_history(
        self,
        *,
        item_id: str,
        feature_hash: str,
        days: int,
        limit: int,
        now: datetime | None = None,
    ) -> dict[str, Any]:
        return await self._repository.item_history(
            item_id=item_id,
            feature_hash=feature_hash,
            days=days,
            limit=limit,
            now=now or self._clock(),
        )

    async def valuation_explanation(self, auction_id: str) -> dict[str, Any] | None:
        return await self._repository.valuation_explanation(auction_id)

    async def refresh(self, *, now: datetime | None = None) -> RefreshSummary:
        moment = now or self._clock()
        cutoff = moment - timedelta(minutes=self._ttl_minutes)
        candidates = await self._repository.select_for_valuation(
            limit=self._valuation_limit,
            ttl_cutoff=cutoff,
            now=moment,
        )

        valued = 0
        skipped = 0
        for candidate in candidates:
            valuation = await self._valuations.value_listing(
                candidate.listing,
                as_of=moment,
            )
            # Store no-estimate results too: the row marks the attempt and the TTL prevents
            # re-valuing the same dead candidate every cycle.
            await self._valuations.store(valuation, stored_at=moment)
            if valuation.estimate is None:
                skipped += 1
                continue
            valued += 1

        opportunities = await self.rank(
            OpportunityFilters(min_confidence=Confidence.LOW, limit=500),
            now=moment,
        )
        await self._repository.sync_alerts(opportunities, updated_at=moment)
        published = opportunities[: self._publish_limit]
        if self._hub is not None:
            await self._hub.publish(published)

        summary = RefreshSummary(
            candidates=len(candidates),
            valued=valued,
            skipped=skipped,
            ranked=len(opportunities),
            published=len(published),
        )
        logger.info(
            "ranking refresh: %s candidates, %s valued, %s ranked, %s published",
            summary.candidates,
            summary.valued,
            summary.ranked,
            summary.published,
        )
        return summary
