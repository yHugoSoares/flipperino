import asyncio
import logging
import random
from collections.abc import Awaitable, Callable, Sequence
from dataclasses import dataclass
from datetime import datetime

import httpx

from .schemas import Auction, AuctionPage, EndedAuction, EndedPage

logger = logging.getLogger(__name__)

AUCTIONS_PATH = "/v2/skyblock/auctions"
ENDED_PATH = "/v2/skyblock/auctions_ended"

SleepFn = Callable[[float], Awaitable[None]]


class CollectorError(RuntimeError):
    """Raised when the auction feed cannot be fetched or parsed."""


class CollectorHTTPError(CollectorError):
    def __init__(self, status_code: int, url: str) -> None:
        super().__init__(f"HTTP {status_code} from {url}")
        self.status_code = status_code
        self.url = url


@dataclass(frozen=True, slots=True)
class SnapshotFetch:
    auctions: tuple[Auction, ...]
    pages_fetched: int
    total_pages: int
    last_updated: datetime | None
    duplicate_ids: int


class HypixelAuctionsClient:
    """Small, rate-limit-aware client for the public SkyBlock auction endpoints.

    The endpoints are public and Cloudflare-cached. This client still paces page requests, honors
    Retry-After and RateLimit-Reset, and backs off on 429/5xx instead of hammering the API.
    """

    def __init__(
        self,
        *,
        base_url: str = "https://api.hypixel.net",
        user_agent: str = "Flipperino/0.2",
        api_key: str | None = None,
        timeout_seconds: float = 20.0,
        max_retries: int = 3,
        backoff_base_seconds: float = 0.5,
        sleep: SleepFn = asyncio.sleep,
        transport: httpx.AsyncBaseTransport | None = None,
    ) -> None:
        self._max_retries = max_retries
        self._backoff_base_seconds = backoff_base_seconds
        self._sleep = sleep
        headers = {
            "User-Agent": user_agent,
            "Accept": "application/json",
        }
        if api_key:
            if not base_url.lower().startswith("https://"):
                raise ValueError("HYPIXEL_API_KEY is only sent over HTTPS")
            headers["API-Key"] = api_key
        self._client = httpx.AsyncClient(
            base_url=base_url.rstrip("/"),
            timeout=timeout_seconds,
            transport=transport,
            headers=headers,
        )

    async def aclose(self) -> None:
        await self._client.aclose()

    async def fetch_page(self, page: int) -> AuctionPage:
        payload = await self._get_json(AUCTIONS_PATH, params={"page": page})
        parsed = AuctionPage.model_validate(payload)
        self._attach_raw(parsed.auctions, payload.get("auctions"))
        return parsed

    async def fetch_all(self, *, max_pages: int = 0, page_delay: float = 0.0) -> SnapshotFetch:
        first = await self.fetch_page(0)
        pages: list[AuctionPage] = [first]
        page_count = first.total_pages or 1
        if max_pages > 0:
            page_count = min(page_count, max_pages)

        last_updated = first.last_updated
        for page_number in range(1, page_count):
            if page_delay > 0:
                await self._sleep(page_delay)
            page = await self.fetch_page(page_number)
            pages.append(page)
            if (
                page.last_updated is not None
                and last_updated is not None
                and page.last_updated != last_updated
            ):
                logger.warning(
                    "auction snapshot refreshed mid-fetch (page %s): %s -> %s",
                    page_number,
                    last_updated,
                    page.last_updated,
                )
                last_updated = max(last_updated, page.last_updated)

        auctions: dict[str, Auction] = {}
        duplicate_ids = 0
        for page in pages:
            for auction in page.auctions:
                if auction.auction_id in auctions:
                    duplicate_ids += 1
                    continue
                auctions[auction.auction_id] = auction

        return SnapshotFetch(
            auctions=tuple(auctions.values()),
            pages_fetched=len(pages),
            total_pages=first.total_pages,
            last_updated=last_updated,
            duplicate_ids=duplicate_ids,
        )

    async def fetch_ended(self) -> Sequence[EndedAuction]:
        payload = await self._get_json(ENDED_PATH)
        parsed = EndedPage.model_validate(payload)
        self._attach_raw(parsed.auctions, payload.get("auctions"))
        return parsed.auctions

    @staticmethod
    def _attach_raw(
        models: Sequence[Auction | EndedAuction],
        raw_items: object,
    ) -> None:
        if not isinstance(raw_items, list):
            return
        for model, raw in zip(models, raw_items, strict=False):
            if isinstance(raw, dict):
                model.raw = raw

    async def _get_json(
        self,
        path: str,
        *,
        params: dict[str, int] | None = None,
    ) -> dict[str, object]:
        url = f"{self._client.base_url}{path.lstrip('/')}"
        last_error: Exception | None = None

        for attempt in range(self._max_retries + 1):
            try:
                response = await self._client.get(path, params=params)
            except httpx.HTTPError as exc:
                last_error = exc
                if attempt == self._max_retries:
                    break
                await self._sleep(self._backoff_delay(attempt))
                continue

            self._log_rate_limit(response)
            if response.status_code == 429 or response.status_code >= 500:
                last_error = CollectorHTTPError(response.status_code, url)
                if attempt == self._max_retries:
                    break
                await self._sleep(self._retry_delay(response, attempt))
                continue

            if response.status_code != 200:
                raise CollectorHTTPError(response.status_code, url)

            try:
                payload = response.json()
            except ValueError as exc:
                raise CollectorError(f"invalid JSON from {url}") from exc

            if not isinstance(payload, dict) or not payload.get("success", False):
                raise CollectorError(f"unsuccessful payload from {url}")

            return payload

        raise CollectorError(f"failed to fetch {url}: {last_error}") from last_error

    @staticmethod
    def _log_rate_limit(response: httpx.Response) -> None:
        remaining = response.headers.get("RateLimit-Remaining")
        if remaining is not None:
            logger.debug("hypixel rate limit remaining: %s", remaining)

    def _backoff_delay(self, attempt: int) -> float:
        base: float = self._backoff_base_seconds * (2**attempt)
        jitter: float = random.uniform(0, self._backoff_base_seconds)
        return float(base + jitter)

    def _retry_delay(self, response: httpx.Response, attempt: int) -> float:
        for header in ("Retry-After", "RateLimit-Reset"):
            raw = response.headers.get(header)
            if raw is None:
                continue
            try:
                return min(max(float(raw), 0.0), 30.0)
            except ValueError:
                logger.debug("ignoring unparseable %s header: %s", header, raw)
        return self._backoff_delay(attempt)
