import asyncio
import logging
import time
from contextlib import suppress
from datetime import UTC, datetime

from .service import CollectorService

logger = logging.getLogger(__name__)


def next_cycle_delay(interval_seconds: float, elapsed_seconds: float) -> float:
    """Delay before the next cycle start, measured start-to-start.

    The ended-auction feed only covers the last 60 seconds. Waiting a full interval *after* a
    cycle would leave a gap wider than the feed window and miss sales.
    """

    return max(0.0, interval_seconds - elapsed_seconds)


async def run_collector_forever(
    service: CollectorService,
    *,
    interval_seconds: int,
    stop_event: asyncio.Event,
) -> None:
    """Run one cycle per interval until the stop event is set.

    Cycles are scheduled start-to-start. Failures are logged and do not kill the loop; the next
    cycle still starts on schedule.
    """

    while not stop_event.is_set():
        started_at = time.monotonic()
        wall_started_at = datetime.now(UTC)
        try:
            summary = await service.run_once()
            logger.info("collector cycle finished in %s", datetime.now(UTC) - wall_started_at)
            logger.debug("collector summary: %s", summary)
        except asyncio.CancelledError:
            raise
        except Exception:
            logger.exception("collector cycle failed; retrying on schedule")

        delay = next_cycle_delay(interval_seconds, time.monotonic() - started_at)
        if delay <= 0:
            await asyncio.sleep(0)
            continue
        with suppress(TimeoutError):
            await asyncio.wait_for(stop_event.wait(), timeout=delay)
