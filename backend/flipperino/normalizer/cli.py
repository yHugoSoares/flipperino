import argparse
import asyncio
import dataclasses
import json
import logging
from collections import Counter
from typing import Any

from ..config import Settings, get_settings
from ..db import build_engine, build_session_factory
from .repository import SqlNormalizerRepository
from .service import BatchSummary, NormalizerService


def _parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="flipperino.normalizer")
    parser.add_argument("--limit", type=int, default=1000, help="items per batch")
    parser.add_argument(
        "--all",
        action="store_true",
        help="drain until no pending auctions remain",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="report pending work without writing",
    )
    return parser


async def _run(args: argparse.Namespace, settings: Settings) -> dict[str, Any]:
    engine = build_engine(settings)
    try:
        repository = SqlNormalizerRepository(build_session_factory(engine))

        if args.dry_run:
            pending = await repository.select_pending(args.limit)
            return {
                "mode": "dry-run",
                "pending": await repository.count_pending(),
                "sample_auctions": [auction.auction_id for auction in pending[:5]],
            }

        service = NormalizerService(repository)

        if args.all:
            totals: Counter[str] = Counter()
            processed = 0
            failed = 0
            remaining = 0
            while True:
                summary = await service.run_batch(args.limit)
                if summary.processed == 0:
                    remaining = summary.remaining
                    break
                processed += summary.processed
                failed += summary.failed
                totals.update(summary.by_category)
                remaining = summary.remaining
            return {
                "mode": "persist",
                "processed": processed,
                "failed": failed,
                "by_category": dict(sorted(totals.items())),
                "remaining": remaining,
            }

        batch: BatchSummary = await service.run_batch(args.limit)
        return {"mode": "persist", **dataclasses.asdict(batch)}
    finally:
        await engine.dispose()


def main(argv: list[str] | None = None) -> int:
    settings = get_settings()
    logging.basicConfig(
        level=settings.log_level.upper(),
        format="%(asctime)s %(levelname)s %(name)s %(message)s",
    )
    args = _parser().parse_args(argv)
    if args.limit < 1:
        logging.getLogger(__name__).error("--limit must be at least 1")
        return 2

    try:
        result = asyncio.run(_run(args, settings))
    except Exception as exc:
        logging.getLogger(__name__).error("normalizer run failed: %s", exc)
        return 1

    print(json.dumps(result, indent=2, default=str))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
