import asyncio
from contextlib import suppress
from dataclasses import dataclass, field

from .filters import OpportunityFilters, matches_filters
from .types import Opportunity


@dataclass(slots=True)
class HubSubscription:
    id: int
    filters: OpportunityFilters
    queue: asyncio.Queue[tuple[int, Opportunity]] = field(
        default_factory=lambda: asyncio.Queue(maxsize=200)
    )


class OpportunityHub:
    """In-process fan-out for ranked opportunities.

    Single-worker only for the MVP: the hub lives in the API process. Multi-worker deployments
    would need a shared bus (for example PostgreSQL LISTEN/NOTIFY) instead.
    """

    def __init__(self, *, max_queue: int = 200) -> None:
        self._max_queue = max_queue
        self._subscriptions: dict[int, HubSubscription] = {}
        self._next_id = 1
        self._sequence = 0
        self._latest: list[Opportunity] = []

    @property
    def sequence(self) -> int:
        return self._sequence

    def subscribe(self, filters: OpportunityFilters) -> HubSubscription:
        subscription = HubSubscription(
            id=self._next_id,
            filters=filters,
            queue=asyncio.Queue(maxsize=self._max_queue),
        )
        self._next_id += 1
        self._subscriptions[subscription.id] = subscription
        return subscription

    def unsubscribe(self, subscription: HubSubscription) -> None:
        self._subscriptions.pop(subscription.id, None)

    async def publish(self, opportunities: list[Opportunity]) -> int:
        self._sequence += 1
        self._latest = list(opportunities)
        sequence = self._sequence

        for subscription in list(self._subscriptions.values()):
            for opportunity in opportunities:
                if not matches_filters(opportunity, subscription.filters):
                    continue
                self._offer(subscription, sequence, opportunity)

        return sequence

    def snapshot(self, filters: OpportunityFilters) -> list[Opportunity]:
        matched = [item for item in self._latest if matches_filters(item, filters)]
        return matched[: filters.limit]

    def _offer(
        self,
        subscription: HubSubscription,
        sequence: int,
        opportunity: Opportunity,
    ) -> None:
        if subscription.queue.full():
            with suppress(asyncio.QueueEmpty):
                subscription.queue.get_nowait()
        subscription.queue.put_nowait((sequence, opportunity))
