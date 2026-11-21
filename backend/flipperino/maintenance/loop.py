import asyncio
import logging
import time
from contextlib import suppress

from .service import CleanupService

logger = logging.getLogger(__name__)


async def run_cleanup_forever(
    service: CleanupService,
    *,
    retention_days: int,
    interval_hours: int,
    stop_event: asyncio.Event,
) -> None:
    """Run cleanup immediately, then start-to-start every interval."""

    while not stop_event.is_set():
        started = time.monotonic()
        try:
            summary = await service.run(retention_days)
            logger.info(
                "cleanup: %s sales, %s auctions, %s features, %s valuations, %s alerts, %s runs "
                "(cutoff %s)",
                summary.sales_deleted,
                summary.auctions_deleted,
                summary.features_deleted,
                summary.valuations_deleted,
                summary.alerts_deleted,
                summary.snapshot_runs_deleted,
                summary.cutoff.isoformat(),
            )
        except asyncio.CancelledError:
            raise
        except Exception:
            logger.exception("cleanup failed; retrying on schedule")

        interval_seconds = max(1, interval_hours) * 3600
        delay = max(0.0, interval_seconds - (time.monotonic() - started))
        if delay <= 0:
            await asyncio.sleep(0)
            continue
        with suppress(TimeoutError):
            await asyncio.wait_for(stop_event.wait(), timeout=delay)
