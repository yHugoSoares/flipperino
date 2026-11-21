import logging
from collections.abc import Callable
from datetime import UTC, datetime

from .engine import (
    HALF_LIFE_HOURS,
    MIN_SIMILARITY,
    TOP_K_COMPARABLES,
    WINDOW_HOURS,
    build_valuation,
)
from .fees import CURRENT_FEES, FeeSchedule
from .repository import ValuationRepository
from .types import ListingSnapshot, Valuation

logger = logging.getLogger(__name__)

MAX_CANDIDATES = 500


def utcnow() -> datetime:
    return datetime.now(UTC)


class ValuationService:
    def __init__(
        self,
        repository: ValuationRepository,
        *,
        schedule: FeeSchedule = CURRENT_FEES,
        window_hours: int = WINDOW_HOURS,
        half_life_hours: float = HALF_LIFE_HOURS,
        min_similarity: float = MIN_SIMILARITY,
        max_candidates: int = MAX_CANDIDATES,
        top_k: int = TOP_K_COMPARABLES,
        clock: Callable[[], datetime] = utcnow,
    ) -> None:
        self._repository = repository
        self._schedule = schedule
        self._window_hours = window_hours
        self._half_life_hours = half_life_hours
        self._min_similarity = min_similarity
        self._max_candidates = max_candidates
        self._top_k = top_k
        self._clock = clock

    async def value_listing(
        self,
        listing: ListingSnapshot,
        *,
        as_of: datetime | None = None,
        use_market_ceiling: bool = True,
    ) -> Valuation:
        moment = as_of or self._clock()
        candidates = await self._repository.find_comparables(
            listing.features.item_id,
            as_of=moment,
            window_hours=self._window_hours,
            limit=self._max_candidates,
        )
        market_ceiling = None
        if use_market_ceiling:
            market_ceiling = await self._repository.find_market_ceiling(
                auction_id=listing.auction_id,
                feature_hash=listing.feature_hash,
                buy_price=listing.buy_price,
                as_of=moment,
            )
        return build_valuation(
            listing,
            list(candidates),
            as_of=moment,
            schedule=self._schedule,
            window_hours=self._window_hours,
            half_life_hours=self._half_life_hours,
            min_similarity=self._min_similarity,
            top_k=self._top_k,
            market_ceiling=market_ceiling,
        )

    async def value_auction(
        self,
        auction_id: str,
        *,
        as_of: datetime | None = None,
        store: bool = False,
    ) -> Valuation | None:
        listing = await self._repository.find_listing(auction_id)
        if listing is None:
            return None
        valuation = await self.value_listing(listing, as_of=as_of)
        if store:
            await self.store(valuation)
        return valuation

    async def store(
        self,
        valuation: Valuation,
        *,
        stored_at: datetime | None = None,
    ) -> None:
        await self._repository.store_valuation(valuation, stored_at=stored_at)
