from collections.abc import Mapping, Sequence
from datetime import datetime

from .schemas import Auction, EndedAuction
from .types import AuctionState, SaleEvent, SnapshotDiff


def diff_snapshots(
    previous: Mapping[str, AuctionState],
    current: Sequence[Auction],
    ended: Sequence[EndedAuction],
    *,
    now: datetime,
) -> SnapshotDiff:
    """Classify auctions by comparing the previous snapshot, the current one, and the ended feed.

    Rules:
    - present now, absent before -> new
    - present now and before -> still active
    - absent now, present in ended feed with a buyer and a positive price -> sold
    - absent now, otherwise -> expired (including ended-without-buyer and early removals)

    An ended entry is only a sale when it has a buyer and a positive price; the feed also contains
    auctions that ended without a bid.
    """

    current_by_id: dict[str, Auction] = {}
    duplicate_ids = 0
    for auction in current:
        if auction.auction_id in current_by_id:
            duplicate_ids += 1
            continue
        current_by_id[auction.auction_id] = auction

    ended_by_id: dict[str, EndedAuction] = {}
    for ended_entry in ended:
        ended_by_id.setdefault(ended_entry.auction_id, ended_entry)

    new: list[Auction] = []
    still_active: list[Auction] = []
    for auction_id, auction in current_by_id.items():
        if auction_id in previous:
            still_active.append(auction)
        else:
            new.append(auction)

    sold: list[SaleEvent] = []
    expired: list[AuctionState] = []
    expired_early = 0
    for auction_id, state in previous.items():
        if auction_id in current_by_id:
            continue

        entry = ended_by_id.get(auction_id)
        if entry is not None and entry.buyer_uuid and entry.price > 0:
            sold.append(
                SaleEvent(
                    auction_id=auction_id,
                    seller_uuid=entry.seller_uuid,
                    buyer_uuid=entry.buyer_uuid,
                    price=entry.price,
                    bin=entry.bin,
                    sold_at=entry.sold_at or state.end_time or now,
                )
            )
        else:
            expired.append(state)
            if state.end_time is not None and state.end_time > now:
                expired_early += 1

    unknown_sales = sum(
        1
        for auction_id in ended_by_id
        if auction_id not in previous and auction_id not in current_by_id
    )

    return SnapshotDiff(
        new=tuple(new),
        still_active=tuple(still_active),
        sold=tuple(sold),
        expired=tuple(expired),
        unknown_sales=unknown_sales,
        duplicate_ids=duplicate_ids,
        expired_early=expired_early,
    )
