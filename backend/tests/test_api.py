import asyncio
import json
from collections.abc import Iterator
from datetime import UTC, date, datetime, timedelta
from pathlib import Path
from typing import Any

import pytest
from fastapi.testclient import TestClient
from jsonschema import Draft202012Validator
from sqlalchemy.ext.asyncio import async_sessionmaker, create_async_engine

from flipperino.config import get_settings
from flipperino.main import create_app
from flipperino.models import (
    AuctionRow,
    Base,
    ItemFeatureRow,
    SaleRow,
    ValuationRow,
)
from flipperino.normalizer.categories import Category
from flipperino.normalizer.features import NORMALIZER_VERSION, ItemFeatures, compute_feature_hash

NOW = datetime(2026, 11, 21, 12, 0, tzinfo=UTC)
SCHEMAS = Path(__file__).resolve().parents[2] / "shared" / "schemas"


def _schema(name: str) -> dict[str, Any]:
    data: dict[str, Any] = json.loads((SCHEMAS / f"{name}.json").read_text(encoding="utf-8"))
    return data


def _validate(name: str, payload: Any) -> None:
    errors = sorted(Draft202012Validator(_schema(name)).iter_errors(payload), key=str)
    assert not errors, "\n".join(f"{error.json_path}: {error.message}" for error in errors)


def _features(item_id: str, tier: str = "MYTHIC") -> ItemFeatures:
    return ItemFeatures(
        item_id=item_id,
        category=Category.DUNGEON_WEAPON,
        tier=tier,
        reforge="heroic",
        stars=5,
        enchantments={"sharpness": 5},
    )


async def _seed(database_url: str) -> None:
    engine = create_async_engine(database_url)
    async with engine.begin() as connection:
        await connection.run_sync(Base.metadata.create_all)
    sessions = async_sessionmaker(engine, expire_on_commit=False)
    current = datetime.now(UTC)

    rows = [
        ("a", "HYPERION", 4_200_000, 2_000_000, "high"),
        ("b", "TERMINATOR", 10_000_000, 500_000, "med"),
    ]

    async with sessions() as session:
        for auction_id, item_id, buy_price, net_profit, confidence in rows:
            features = _features(item_id)
            feature_hash = compute_feature_hash(features)
            session.add(
                AuctionRow(
                    auction_id=auction_id,
                    item_name=f"Item {item_id}",
                    tier=features.tier,
                    item_id=item_id,
                    starting_bid=buy_price,
                    highest_bid=0,
                    bin=True,
                    status="active",
                    first_seen_at=current - timedelta(hours=1),
                    last_seen_at=current,
                    end_time=current + timedelta(days=30),
                    raw={"item_bytes": ""},
                )
            )
            session.add(
                ItemFeatureRow(
                    auction_id=auction_id,
                    item_id=item_id,
                    category=features.category.value,
                    tier=features.tier,
                    feature_hash=feature_hash,
                    normalizer_version=NORMALIZER_VERSION,
                    features=features.model_dump(mode="json"),
                    normalized_at=NOW,
                )
            )
            session.add(
                ValuationRow(
                    auction_id=auction_id,
                    item_id=item_id,
                    feature_hash=feature_hash,
                    model_version="valuation-v1",
                    as_of=NOW,
                    buy_price=buy_price,
                    resale_low=5_100_000,
                    resale_median=5_600_000,
                    resale_high=6_100_000,
                    listing_fee=56_000,
                    collection_tax=56_000,
                    total_fees=112_000,
                    net_profit_low=800_000,
                    net_profit_median=net_profit,
                    net_profit_high=1_800_000,
                    margin=0.31,
                    confidence=confidence,
                    expected_hold_hours=12.0,
                    comparable_count=20,
                    exact_count=20,
                    effective_sample_size=18.0,
                    average_similarity=1.0,
                    newest_comparable_at=NOW - timedelta(hours=1),
                    risk_flags=[],
                    reasoning=["20 comparable sales"],
                    fee_schedule_date=date(2026, 11, 20),
                    fees_in_game_verified=False,
                    created_at=NOW,
                )
            )
            session.add(
                SaleRow(
                    auction_id=auction_id,
                    seller_uuid="seller",
                    buyer_uuid="buyer",
                    price=5_500_000,
                    bin=True,
                    sold_at=NOW - timedelta(hours=2),
                )
            )
        await session.commit()

    await engine.dispose()


@pytest.fixture
def client(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> Iterator[TestClient]:
    database_url = f"sqlite+aiosqlite:///{tmp_path / 'api.db'}"
    monkeypatch.setenv("FLIPPERINO_DATABASE_URL", database_url)
    monkeypatch.setenv("FLIPPERINO_COLLECTOR_ENABLED", "false")
    get_settings.cache_clear()
    asyncio.run(_seed(database_url))
    app = create_app()
    with TestClient(app) as test_client:
        yield test_client
    get_settings.cache_clear()


def test_opportunities_rest_filters_and_contract(client: TestClient) -> None:
    response = client.get("/opportunities")
    assert response.status_code == 200
    payload = response.json()
    assert len(payload) == 2
    for opportunity in payload:
        _validate("opportunity", opportunity)

    filtered = client.get("/opportunities", params={"purse": 5_000_000})
    assert filtered.status_code == 200
    assert [item["auctionId"] for item in filtered.json()] == ["a"]

    invalid = client.get("/opportunities", params={"min_confidence": "certain"})
    assert invalid.status_code == 422


def test_readiness_checks_the_database(client: TestClient) -> None:
    response = client.get("/readyz")

    assert response.status_code == 200
    assert response.json() == {"status": "ready", "database": "ok"}


def test_readiness_without_database(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.delenv("FLIPPERINO_DATABASE_URL", raising=False)
    get_settings.cache_clear()
    app = create_app()
    with TestClient(app) as test_client:
        assert test_client.get("/readyz").status_code == 503
    get_settings.cache_clear()


def test_item_history_contract(client: TestClient) -> None:
    feature_hash = compute_feature_hash(_features("HYPERION"))
    response = client.get(
        "/items/HYPERION/history",
        params={"feature_hash": feature_hash, "days": 30},
    )

    assert response.status_code == 200
    _validate("item-history", response.json())
    assert response.json()["points"][0]["salePrice"] == 5_500_000


def test_valuation_explanation_contract(client: TestClient) -> None:
    response = client.get("/valuations/a")

    assert response.status_code == 200
    _validate("valuation-explanation", response.json())
    assert client.get("/valuations/missing").status_code == 404


def test_websocket_snapshot_respects_filters(client: TestClient) -> None:
    with client.websocket_connect("/ws/opportunities?min_profit=1000000") as websocket:
        message = websocket.receive_json()

    _validate("ws-envelope", message)
    assert message["type"] == "snapshot"
    assert message["payload"]["count"] == 1
    _validate("opportunity", message["payload"]["opportunities"][0])


def test_websocket_ping_and_invalid_filters(client: TestClient) -> None:
    with client.websocket_connect("/ws/opportunities") as websocket:
        snapshot = websocket.receive_json()
        assert snapshot["type"] == "snapshot"
        websocket.send_text("ping")
        heartbeat = websocket.receive_json()
        assert heartbeat["type"] == "heartbeat"

    with client.websocket_connect("/ws/opportunities?min_confidence=certain") as websocket:
        error = websocket.receive_json()

    assert error["type"] == "error"
    assert error["payload"]["code"] == "INVALID_FILTERS"


def test_websocket_emits_heartbeat(
    client: TestClient,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    import flipperino.api.routes as routes

    monkeypatch.setattr(routes, "HEARTBEAT_SECONDS", 0.05)
    with client.websocket_connect("/ws/opportunities") as websocket:
        snapshot = websocket.receive_json()
        assert snapshot["type"] == "snapshot"
        heartbeat = websocket.receive_json()

    _validate("ws-envelope", heartbeat)
    assert heartbeat["type"] == "heartbeat"


def test_rejects_untrusted_host_headers(client: TestClient) -> None:
    response = client.get("/opportunities", headers={"host": "attacker.example"})

    assert response.status_code == 400


def test_security_headers_are_present(client: TestClient) -> None:
    response = client.get("/healthz")

    assert response.headers["x-content-type-options"] == "nosniff"
    assert response.headers["x-frame-options"] == "DENY"
    assert response.headers["referrer-policy"] == "no-referrer"
    assert response.headers["cache-control"] == "no-store"


def test_rejects_oversized_filter_values(client: TestClient) -> None:
    too_many = ",".join(f"ITEM_{index}" for index in range(129))
    too_long = "X" * 65

    assert client.get("/opportunities", params={"blacklist": too_many}).status_code == 422
    assert client.get("/opportunities", params={"whitelist": too_long}).status_code == 422


def test_websocket_rejects_cross_site_origin(client: TestClient) -> None:
    with client.websocket_connect(
        "/ws/opportunities",
        headers={"origin": "https://attacker.example"},
    ) as websocket:
        error = websocket.receive_json()

    assert error["type"] == "error"
    assert error["payload"]["code"] == "ORIGIN_NOT_ALLOWED"


def test_websocket_allows_local_browser_origin(client: TestClient) -> None:
    with client.websocket_connect(
        "/ws/opportunities",
        headers={"origin": "http://localhost:3000"},
    ) as websocket:
        message = websocket.receive_json()

    assert message["type"] == "snapshot"


def test_websocket_connection_limit(
    client: TestClient,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    monkeypatch.setenv("FLIPPERINO_MAX_WS_CONNECTIONS", "1")
    get_settings.cache_clear()
    try:
        with client.websocket_connect("/ws/opportunities") as first:
            assert first.receive_json()["type"] == "snapshot"
            with client.websocket_connect("/ws/opportunities") as second:
                error = second.receive_json()
        assert error["type"] == "error"
        assert error["payload"]["code"] == "TOO_MANY_CONNECTIONS"
    finally:
        get_settings.cache_clear()
