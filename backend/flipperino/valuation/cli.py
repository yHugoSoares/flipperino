import argparse
import asyncio
import json
import logging
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

from ..config import Settings, get_settings
from ..db import build_engine, build_session_factory
from .fees import CURRENT_FEES
from .replay import ReplayService
from .repository import SqlValuationRepository
from .serialization import jsonable
from .service import ValuationService


def _parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="flipperino.valuation")
    subparsers = parser.add_subparsers(dest="command", required=True)

    value = subparsers.add_parser("value", help="value one auction")
    value.add_argument("--auction-id", required=True)
    value.add_argument("--as-of", help="ISO-8601 timestamp; defaults to now")
    value.add_argument("--store", action="store_true", help="persist the valuation")

    replay = subparsers.add_parser("replay", help="replay historical BIN sales")
    replay.add_argument("--limit", type=int, default=0)
    replay.add_argument("--offset", type=int, default=0)
    replay.add_argument("--output", type=Path, help="write the full result as JSON")

    fees = subparsers.add_parser("fees", help="show the fee breakdown for a price")
    fees.add_argument("--price", type=int, required=True)

    return parser


def _parse_timestamp(value: str | None) -> datetime | None:
    if value is None:
        return None
    parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    return parsed if parsed.tzinfo is not None else parsed.replace(tzinfo=UTC)


async def _run(args: argparse.Namespace, settings: Settings) -> dict[str, Any]:
    if args.command == "fees":
        breakdown = CURRENT_FEES.breakdown(args.price)
        return {
            "mode": "fees",
            "price": args.price,
            "listing_fee": breakdown.listing,
            "collection_tax": breakdown.collection,
            "total_fees": breakdown.total,
            "net": breakdown.net,
            "schedule_date": CURRENT_FEES.effective_from.isoformat(),
            "in_game_verified": CURRENT_FEES.in_game_verified,
            "source": CURRENT_FEES.source,
        }

    engine = build_engine(settings)
    try:
        repository = SqlValuationRepository(build_session_factory(engine))
        service = ValuationService(repository)

        if args.command == "value":
            valuation = await service.value_auction(
                args.auction_id,
                as_of=_parse_timestamp(args.as_of),
                store=args.store,
            )
            if valuation is None:
                return {
                    "mode": "value",
                    "error": "auction not found or has no normalizable features",
                    "auction_id": args.auction_id,
                }
            return {"mode": "value", "valuation": jsonable(valuation)}

        result = await ReplayService(repository, service).run(
            limit=args.limit,
            offset=args.offset,
        )
        payload = jsonable(result)
        if args.output is not None:
            args.output.write_text(json.dumps(payload, indent=2), encoding="utf-8")
        return {
            "mode": "replay",
            "metrics": payload["metrics"],
            "prediction_count": len(result.predictions),
            "sample_predictions": payload["predictions"][:10],
            "output": str(args.output) if args.output is not None else None,
        }
    finally:
        await engine.dispose()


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
        logging.getLogger(__name__).error("valuation run failed: %s", exc)
        return 1

    print(json.dumps(result, indent=2, default=str))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
