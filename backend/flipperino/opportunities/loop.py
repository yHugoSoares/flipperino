import asyncio
import logging
import time
from contextlib import suppress

from .service import OpportunityService

logger = logging.getLogger(__name__)


async def run_ranking_forever(
    service: OpportunityService,
    *,
    interval_seconds: int,
    stop_event: asyncio.Event,
) -> None:
    while not stop_event.is_set():
        started = time.monotonic()
        try:
            await service.refresh()
        except asyncio.CancelledError:
            raise
        except Exception:
            logger.exception("ranking refresh failed; retrying on schedule")

        delay = max(0.0, interval_seconds - (time.monotonic() - started))
        if delay <= 0:
            await asyncio.sleep(0)
            continue
        with suppress(TimeoutError):
            await asyncio.wait_for(stop_event.wait(), timeout=delay)
