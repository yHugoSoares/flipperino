import asyncio
import json
from pathlib import Path

import httpx
import pytest

from flipperino.collector.client import (
    CollectorError,
    CollectorHTTPError,
    HypixelAuctionsClient,
)

FIXTURES = Path(__file__).parent / "fixtures"


def _payload(name: str) -> dict[str, object]:
    with (FIXTURES / name).open(encoding="utf-8") as handle:
        data: dict[str, object] = json.load(handle)
    return data


def test_fetch_page_parses_real_shape_and_keeps_raw() -> None:
    async def scenario() -> None:
        def handler(_: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json=_payload("hypixel_auction_page.json"))

        client = HypixelAuctionsClient(
            base_url="https://api.test",
            transport=httpx.MockTransport(handler),
        )
        try:
            page = await client.fetch_page(0)
        finally:
            await client.aclose()

        assert page.total_pages == 1
        assert len(page.auctions) == 2
        auction = page.auctions[0]
        assert auction.auction_id == "11111111-1111-4111-8111-111111111111"
        assert auction.item_name == "Heroic Hyperion"
        assert auction.highest_bid == 0
        assert auction.bin is True
        assert auction.end_time is not None and auction.end_time.tzinfo is not None
        assert auction.raw["_id"] == auction.auction_id

    asyncio.run(scenario())


def test_fetch_all_pages_dedupes_and_paces_requests() -> None:
    sleeps: list[float] = []

    async def fake_sleep(seconds: float) -> None:
        sleeps.append(seconds)

    async def scenario() -> None:
        first = _payload("hypixel_auction_page.json")
        first["totalPages"] = 2
        first["auctions"] = [first["auctions"][0]]  # type: ignore[index]
        second = _payload("hypixel_auction_page.json")
        second["page"] = 1
        second["auctions"] = [
            second["auctions"][0],  # type: ignore[index]
            second["auctions"][1],  # type: ignore[index]
        ]

        def handler(request: httpx.Request) -> httpx.Response:
            page = int(request.url.params["page"])
            return httpx.Response(200, json=first if page == 0 else second)

        client = HypixelAuctionsClient(
            base_url="https://api.test",
            transport=httpx.MockTransport(handler),
            sleep=fake_sleep,
        )
        try:
            snapshot = await client.fetch_all(page_delay=0.25)
        finally:
            await client.aclose()

        assert snapshot.pages_fetched == 2
        assert len(snapshot.auctions) == 2
        assert snapshot.duplicate_ids == 1
        assert sleeps == [0.25]

    asyncio.run(scenario())


def test_rejects_api_key_over_plain_http() -> None:
    with pytest.raises(ValueError, match="HTTPS"):
        HypixelAuctionsClient(base_url="http://api.test", api_key="secret-key")


def test_sends_api_key_only_when_configured() -> None:
    async def scenario() -> None:
        seen: dict[str, str | None] = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["key"] = request.headers.get("API-Key")
            return httpx.Response(200, json=_payload("hypixel_auction_page.json"))

        with_key = HypixelAuctionsClient(
            base_url="https://api.test",
            transport=httpx.MockTransport(handler),
            api_key="secret-key",
        )
        try:
            await with_key.fetch_page(0)
        finally:
            await with_key.aclose()
        assert seen["key"] == "secret-key"

        without_key = HypixelAuctionsClient(
            base_url="https://api.test",
            transport=httpx.MockTransport(handler),
        )
        try:
            await without_key.fetch_page(0)
        finally:
            await without_key.aclose()
        assert seen["key"] is None

    asyncio.run(scenario())


def test_fetch_ended_parses_buyer_and_price() -> None:
    async def scenario() -> None:
        def handler(_: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json=_payload("hypixel_auctions_ended.json"))

        client = HypixelAuctionsClient(
            base_url="https://api.test",
            transport=httpx.MockTransport(handler),
        )
        try:
            ended = await client.fetch_ended()
        finally:
            await client.aclose()

        assert len(ended) == 1
        assert ended[0].auction_id == "33333333-3333-4333-8333-333333333333"
        assert ended[0].buyer_uuid == "99999999-9999-4999-8999-999999999999"
        assert ended[0].price == 5_600_000

    asyncio.run(scenario())


def test_retries_429_and_honors_retry_after() -> None:
    attempts = 0
    sleeps: list[float] = []

    async def fake_sleep(seconds: float) -> None:
        sleeps.append(seconds)

    async def scenario() -> None:
        def handler(_: httpx.Request) -> httpx.Response:
            nonlocal attempts
            attempts += 1
            if attempts == 1:
                return httpx.Response(429, headers={"Retry-After": "0"})
            return httpx.Response(200, json=_payload("hypixel_auction_page.json"))

        client = HypixelAuctionsClient(
            base_url="https://api.test",
            transport=httpx.MockTransport(handler),
            sleep=fake_sleep,
        )
        try:
            page = await client.fetch_page(0)
        finally:
            await client.aclose()

        assert page.page == 0

    asyncio.run(scenario())
    assert attempts == 2
    assert sleeps == [0.0]


def test_gives_up_after_max_retries() -> None:
    attempts = 0
    sleeps: list[float] = []

    async def fake_sleep(seconds: float) -> None:
        sleeps.append(seconds)

    async def scenario() -> None:
        def handler(_: httpx.Request) -> httpx.Response:
            nonlocal attempts
            attempts += 1
            return httpx.Response(503)

        client = HypixelAuctionsClient(
            base_url="https://api.test",
            transport=httpx.MockTransport(handler),
            sleep=fake_sleep,
            max_retries=1,
        )
        try:
            await client.fetch_page(0)
        finally:
            await client.aclose()

    try:
        asyncio.run(scenario())
    except CollectorError:
        pass
    else:
        raise AssertionError("expected CollectorError")

    assert attempts == 2
    assert len(sleeps) == 1


def test_unsuccessful_payload_raises() -> None:
    async def scenario() -> None:
        def handler(_: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"success": False})

        client = HypixelAuctionsClient(
            base_url="https://api.test",
            transport=httpx.MockTransport(handler),
        )
        try:
            try:
                await client.fetch_page(0)
            except CollectorError:
                pass
            else:
                raise AssertionError("expected CollectorError")
        finally:
            await client.aclose()

    asyncio.run(scenario())


def test_unexpected_status_raises_http_error() -> None:
    async def scenario() -> None:
        def handler(_: httpx.Request) -> httpx.Response:
            return httpx.Response(404)

        client = HypixelAuctionsClient(
            base_url="https://api.test",
            transport=httpx.MockTransport(handler),
        )
        try:
            try:
                await client.fetch_page(0)
            except CollectorHTTPError as exc:
                assert exc.status_code == 404
            else:
                raise AssertionError("expected CollectorHTTPError")
        finally:
            await client.aclose()

    asyncio.run(scenario())
