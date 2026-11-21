from datetime import UTC, datetime

from flipperino.collector.diff import diff_snapshots
from flipperino.collector.schemas import Auction, EndedAuction
from flipperino.collector.types import AuctionState

NOW = datetime(2026, 11, 19, 20, 0, tzinfo=UTC)


def _auction(
    auction_id: str,
    *,
    end_time: datetime | None = None,
    highest_bid: int = 0,
) -> Auction:
    return Auction.model_validate(
        {
            "uuid": auction_id,
            "auctioneer": "seller",
            "item_name": f"Item {auction_id}",
            "category": "misc",
            "tier": "RARE",
            "starting_bid": 100,
            "highest_bid_amount": highest_bid,
            "bin": True,
            "start": NOW,
            "end": end_time or NOW,
        }
    )


def _state(auction_id: str, *, end_time: datetime | None = None) -> AuctionState:
    return AuctionState(
        auction_id=auction_id,
        end_time=end_time or NOW,
        highest_bid=0,
        bin=True,
    )


def _ended(
    auction_id: str,
    *,
    buyer: str | None = "buyer",
    price: int = 500,
) -> EndedAuction:
    return EndedAuction.model_validate(
        {
            "auction_id": auction_id,
            "seller": "seller",
            "buyer": buyer,
            "timestamp": NOW,
            "price": price,
            "bin": True,
        }
    )


def test_classifies_new_active_sold_and_expired() -> None:
    previous = {
        "a": _state("a"),
        "b": _state("b"),
        "c": _state("c"),
        "d": _state("d"),
    }
    current = [_auction("a"), _auction("b"), _auction("e")]
    ended = [_ended("c"), _ended("d", buyer=None, price=0)]

    diff = diff_snapshots(previous, current, ended, now=NOW)

    assert [auction.auction_id for auction in diff.new] == ["e"]
    assert [auction.auction_id for auction in diff.still_active] == ["a", "b"]
    assert [sale.auction_id for sale in diff.sold] == ["c"]
    assert [state.auction_id for state in diff.expired] == ["d"]
    assert diff.unknown_sales == 0
    assert diff.duplicate_ids == 0


def test_ended_without_buyer_is_not_a_sale() -> None:
    previous = {"a": _state("a")}
    diff = diff_snapshots(previous, [], [_ended("a", buyer=None, price=0)], now=NOW)

    assert diff.sold == ()
    assert len(diff.expired) == 1


def test_ended_with_zero_price_is_not_a_sale() -> None:
    previous = {"a": _state("a")}
    diff = diff_snapshots(previous, [], [_ended("a", buyer="buyer", price=0)], now=NOW)

    assert diff.sold == ()
    assert len(diff.expired) == 1


def test_unknown_sale_is_counted_not_recorded() -> None:
    diff = diff_snapshots({}, [], [_ended("never-seen")], now=NOW)

    assert diff.sold == ()
    assert diff.unknown_sales == 1


def test_duplicate_auction_ids_are_collapsed() -> None:
    current = [_auction("a"), _auction("a")]
    diff = diff_snapshots({}, current, [], now=NOW)

    assert len(diff.new) == 1
    assert diff.duplicate_ids == 1


def test_vanished_before_end_time_is_flagged_as_early() -> None:
    future = datetime(2026, 11, 19, 21, 0, tzinfo=UTC)
    previous = {"a": _state("a", end_time=future)}
    diff = diff_snapshots(previous, [], [], now=NOW)

    assert len(diff.expired) == 1
    assert diff.expired_early == 1


def test_sale_falls_back_to_previous_end_time() -> None:
    previous = {"a": _state("a")}
    ended = EndedAuction.model_validate(
        {"auction_id": "a", "buyer": "buyer", "price": 500, "bin": True}
    )

    diff = diff_snapshots(previous, [], [ended], now=NOW)

    assert diff.sold[0].sold_at == NOW
