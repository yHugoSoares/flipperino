import argparse
import asyncio
import dataclasses
import json
import logging
from typing import Any

from ..config import Settings, get_settings
from ..db import build_engine, build_session_factory
from .client import HypixelAuctionsClient
from .repository import SqlCollectorRepository
from .service import CollectorService


def _parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="flipperino.collector")
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="fetch and summarize without storage",
    )
    parser.add_argument(
        "--max-pages",
        type=int,
        default=0,
        help="limit pages fetched; 0 uses the configured value",
    )
    return parser


async def _run(args: argparse.Namespace, settings: Settings) -> dict[str, Any]:
    max_pages = args.max_pages or settings.collector_max_pages
    client = HypixelAuctionsClient(
        base_url=settings.collector_base_url,
        user_agent=settings.collector_user_agent,
        api_key=settings.hypixel_api_key,
    )

    try:
        if args.dry_run:
            snapshot = await client.fetch_all(
                max_pages=max_pages,
                page_delay=settings.collector_page_delay_seconds,
            )
            ended = await client.fetch_ended()
            return {
                "mode": "dry-run",
                "pages_fetched": snapshot.pages_fetched,
                "total_pages": snapshot.total_pages,
                "auctions_seen": len(snapshot.auctions),
                "duplicate_ids": snapshot.duplicate_ids,
                "last_updated": snapshot.last_updated,
                "ended_seen": len(ended),
                "sample_auction_ids": [auction.auction_id for auction in snapshot.auctions[:5]],
            }

        engine = build_engine(settings)
        try:
            repository = SqlCollectorRepository(build_session_factory(engine))
            service = CollectorService(
                client,
                repository,
                max_pages=max_pages,
                page_delay=settings.collector_page_delay_seconds,
            )
            summary = await service.run_once()
            return {"mode": "persist", **dataclasses.asdict(summary)}
        finally:
            await engine.dispose()
    finally:
        await client.aclose()


def main(argv: list[str] | None = None) -> int:
    settings = get_settings()
    logging.basicConfig(
        level=settings.log_level.upper(),
        format="%(asctime)s %(levelname)s %(name)s %(message)s",
    )
    args = _parser().parse_args(argv)

    try:
        result = asyncio.run(_run(args, settings))
    except Exception as exc:
        logging.getLogger(__name__).error("collector run failed: %s", exc)
        return 1

    print(json.dumps(result, indent=2, default=str))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
