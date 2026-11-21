import asyncio
from datetime import UTC, datetime

from flipperino.normalizer.categories import Category
from flipperino.opportunities.filters import OpportunityFilters
from flipperino.opportunities.hub import OpportunityHub
from flipperino.opportunities.types import Opportunity
from flipperino.valuation.types import Confidence

NOW = datetime(2026, 11, 21, 12, 0, tzinfo=UTC)


def _opportunity(auction_id: str, net_profit: int = 1_000_000) -> Opportunity:
    return Opportunity(
        id=f"opp_{auction_id}",
        auction_id=auction_id,
        item_id="HYPERION",
        item_name="Heroic Hyperion",
        tier="MYTHIC",
        category=Category.DUNGEON_WEAPON,
        feature_hash="9f2c4a7d1e5b8c30",
        buy_price=4_000_000,
        resale_low=5_000_000,
        resale_median=5_600_000,
        resale_high=6_100_000,
        net_profit=net_profit,
        margin=0.3,
        confidence=Confidence.HIGH,
        expected_hold_hours=10,
        risk_flags=(),
        ends_at=NOW,
        updated_at=NOW,
    )


def test_publish_fans_out_to_matching_subscribers() -> None:
    async def scenario() -> None:
        hub = OpportunityHub()
        matching = hub.subscribe(OpportunityFilters(min_profit=500_000))
        filtered = hub.subscribe(OpportunityFilters(min_profit=2_000_000))

        sequence = await hub.publish([_opportunity("a"), _opportunity("b", 3_000_000)])

        assert sequence == 1
        first = matching.queue.get_nowait()
        second = matching.queue.get_nowait()
        assert first[0] == 1
        assert {first[1].auction_id, second[1].auction_id} == {"a", "b"}
        assert filtered.queue.qsize() == 1
        assert filtered.queue.get_nowait()[1].auction_id == "b"

    asyncio.run(scenario())


def test_snapshot_applies_filters_and_limit() -> None:
    async def scenario() -> None:
        hub = OpportunityHub()
        await hub.publish([_opportunity("a"), _opportunity("b", 3_000_000)])

        assert [item.auction_id for item in hub.snapshot(OpportunityFilters())] == ["a", "b"]
        assert [
            item.auction_id
            for item in hub.snapshot(OpportunityFilters(limit=1))
        ] == ["a"]

    asyncio.run(scenario())


def test_slow_subscriber_drops_oldest_frame() -> None:
    async def scenario() -> None:
        hub = OpportunityHub(max_queue=1)
        subscription = hub.subscribe(OpportunityFilters())

        await hub.publish([_opportunity("a")])
        await hub.publish([_opportunity("b", 2_000_000)])

        assert subscription.queue.qsize() == 1
        _, opportunity = subscription.queue.get_nowait()
        assert opportunity.auction_id == "b"

    asyncio.run(scenario())


def test_unsubscribe_stops_delivery() -> None:
    async def scenario() -> None:
        hub = OpportunityHub()
        subscription = hub.subscribe(OpportunityFilters())
        hub.unsubscribe(subscription)

        await hub.publish([_opportunity("a")])

        assert subscription.queue.empty()

    asyncio.run(scenario())
