import argparse
import asyncio
import dataclasses
import json
import logging

from ..config import Settings, get_settings
from ..db import build_engine, build_session_factory
from .service import CleanupService


def _parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="flipperino.maintenance")
    parser.add_argument(
        "--days",
        type=int,
        default=0,
        help="retention window; 0 uses FLIPPERINO_RETENTION_DAYS",
    )
    return parser


async def _run(args: argparse.Namespace, settings: Settings) -> dict[str, object]:
    retention = args.days or settings.retention_days
    if retention < 1:
        raise ValueError("retention must be at least one day")

    engine = build_engine(settings)
    try:
        service = CleanupService(build_session_factory(engine))
        summary = await service.run(retention)
        return {"mode": "cleanup", "retention_days": retention, **dataclasses.asdict(summary)}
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
        logging.getLogger(__name__).error("cleanup failed: %s", exc)
        return 1
    print(json.dumps(result, indent=2, default=str))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
