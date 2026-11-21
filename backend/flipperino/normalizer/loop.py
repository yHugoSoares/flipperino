import asyncio
import logging
from contextlib import suppress

from .service import NormalizerService

logger = logging.getLogger(__name__)


async def run_normalizer_forever(
    service: NormalizerService,
    *,
    batch_size: int,
    idle_interval_seconds: int,
    stop_event: asyncio.Event,
) -> None:
    """Drain pending auctions continuously, then idle between checks.

    A failed batch is logged and retried after the idle interval; individual item failures are
    contained inside the service and do not stop the loop.
    """

    while not stop_event.is_set():
        try:
            summary = await service.run_batch(batch_size)
        except asyncio.CancelledError:
            raise
        except Exception:
            logger.exception("normalizer batch failed; retrying in %ss", idle_interval_seconds)
            with suppress(TimeoutError):
                await asyncio.wait_for(stop_event.wait(), timeout=idle_interval_seconds)
            continue

        if summary.processed == 0:
            with suppress(TimeoutError):
                await asyncio.wait_for(stop_event.wait(), timeout=idle_interval_seconds)
        else:
            await asyncio.sleep(0.05)
