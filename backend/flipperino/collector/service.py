import logging
from collections.abc import Callable, Sequence
from datetime import UTC, datetime
from typing import Protocol

from .client import CollectorError, SnapshotFetch
from .diff import diff_snapshots
from .repository import CollectorRepository
from .schemas import EndedAuction
from .types import RunSummary

logger = logging.getLogger(__name__)


class AuctionsSource(Protocol):
    async def fetch_all(self, *, max_pages: int = 0, page_delay: float = 0.0) -> SnapshotFetch: ...

    async def fetch_ended(self) -> Sequence[EndedAuction]: ...


def utcnow() -> datetime:
    return datetime.now(UTC)


class CollectorService:
    """Runs one fetch -> diff -> persist cycle.

    The service is deliberately synchronous with respect to a cycle: a new run starts only after
    the previous one finishes, so overlapping snapshots cannot corrupt the diff.
    """

    def __init__(
        self,
        source: AuctionsSource,
        repository: CollectorRepository,
        *,
        max_pages: int = 0,
        page_delay: float = 0.0,
        clock: Callable[[], datetime] = utcnow,
    ) -> None:
        self._source = source
        self._repository = repository
        self._max_pages = max_pages
        self._page_delay = page_delay
        self._clock = clock

    async def run_once(self) -> RunSummary:
        started_at = self._clock()
        run_id = await self._repository.start_run(started_at)

        try:
            snapshot = await self._source.fetch_all(
                max_pages=self._max_pages,
                page_delay=self._page_delay,
            )
            if snapshot.pages_fetched < snapshot.total_pages:
                raise CollectorError(
                    "incomplete snapshot: fetched "
                    f"{snapshot.pages_fetched} of {snapshot.total_pages} pages"
                )
            ended = await self._source.fetch_ended()
            previous = await self._repository.load_tracked_auctions()
            observed_at = self._clock()

            diff = diff_snapshots(previous, snapshot.auctions, ended, now=observed_at)
            await self._repository.apply_diff(diff, run_id=run_id, observed_at=observed_at)

            summary = RunSummary(
                run_id=run_id,
                pages_fetched=snapshot.pages_fetched,
                auctions_seen=len(snapshot.auctions),
                new_count=len(diff.new),
                active_count=len(diff.still_active),
                sold_count=len(diff.sold),
                expired_count=len(diff.expired),
                unknown_sales=diff.unknown_sales,
                last_updated=snapshot.last_updated,
                finished_at=self._clock(),
            )
            await self._repository.finish_run(summary)
        except Exception as exc:
            try:
                await self._repository.fail_run(run_id, self._clock(), str(exc))
            except Exception:
                logger.exception("failed to record collector run failure")
            raise

        logger.info(
            "collector run %s: %s auctions, %s new, %s sold, %s expired, %s unknown sales",
            summary.run_id,
            summary.auctions_seen,
            summary.new_count,
            summary.sold_count,
            summary.expired_count,
            summary.unknown_sales,
        )
        return summary
