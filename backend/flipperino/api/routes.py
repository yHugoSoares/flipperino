import asyncio
import logging
from contextlib import suppress
from datetime import UTC, datetime
from typing import Any, Literal

from fastapi import APIRouter, HTTPException, Path, Query, Request, WebSocket, WebSocketDisconnect
from pydantic import ValidationError
from sqlalchemy import text

from ..opportunities.filters import OpportunityFilters, parse_query_filters
from ..opportunities.hub import HubSubscription, OpportunityHub
from ..opportunities.service import OpportunityService

logger = logging.getLogger(__name__)
router = APIRouter()
HEARTBEAT_SECONDS = 20


def _service(request: Request) -> OpportunityService:
    service: OpportunityService | None = getattr(
        request.app.state,
        "opportunity_service",
        None,
    )
    if service is None:
        raise HTTPException(status_code=503, detail="database is not configured")
    return service


def _parse_filters(values: Any) -> OpportunityFilters:
    try:
        return parse_query_filters(values)
    except (ValueError, ValidationError) as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc


def _envelope(
    frame_type: Literal["snapshot", "opportunity", "heartbeat", "error"],
    payload: dict[str, Any],
    sequence: int,
) -> dict[str, Any]:
    return {
        "type": frame_type,
        "ts": datetime.now(UTC).isoformat(),
        "sequence": sequence,
        "payload": payload,
    }


@router.get("/readyz", tags=["system"])
async def readyz(request: Request) -> dict[str, str]:
    engine = getattr(request.app.state, "engine", None)
    if engine is None:
        raise HTTPException(status_code=503, detail="database is not configured")
    try:
        async with engine.connect() as connection:
            await connection.execute(text("SELECT 1"))
    except Exception as exc:
        logger.exception("readiness check failed")
        raise HTTPException(status_code=503, detail="database unavailable") from exc
    return {"status": "ready", "database": "ok"}


@router.get("/opportunities", tags=["opportunities"])
async def list_opportunities(request: Request) -> list[dict[str, Any]]:
    filters = _parse_filters(request.query_params)
    service = _service(request)
    opportunities = await service.rank(filters)
    return [opportunity.as_payload() for opportunity in opportunities]


@router.get("/items/{item_id}/history", tags=["items"])
async def item_history(
    request: Request,
    item_id: str = Path(..., min_length=1, max_length=128),
    feature_hash: str = Query(..., pattern="^[a-f0-9]{16,64}$"),
    days: int = Query(30, ge=1, le=90),
    limit: int = Query(500, ge=1, le=2000),
) -> dict[str, Any]:
    service = _service(request)
    return await service.item_history(
        item_id=item_id,
        feature_hash=feature_hash,
        days=days,
        limit=limit,
    )


@router.get("/valuations/{auction_id}", tags=["valuations"])
async def valuation_explanation(
    request: Request,
    auction_id: str = Path(..., min_length=1, max_length=64),
) -> dict[str, Any]:
    service = _service(request)
    explanation = await service.valuation_explanation(auction_id)
    if explanation is None:
        raise HTTPException(status_code=404, detail="valuation not found")
    return explanation


@router.websocket("/ws/opportunities")
async def opportunities_socket(websocket: WebSocket) -> None:
    try:
        filters = parse_query_filters(websocket.query_params)
    except (ValueError, ValidationError) as exc:
        logger.warning("invalid WebSocket filters: %s", exc)
        await websocket.accept()
        await websocket.send_json(
            _envelope("error", {"code": "INVALID_FILTERS", "message": str(exc)}, 0)
        )
        await websocket.close(code=1008)
        return

    hub: OpportunityHub | None = getattr(websocket.app.state, "hub", None)
    service: OpportunityService | None = getattr(
        websocket.app.state,
        "opportunity_service",
        None,
    )
    await websocket.accept()
    if hub is None or service is None:
        await websocket.send_json(
            _envelope("error", {"code": "UNAVAILABLE", "message": "database is not configured"}, 0)
        )
        await websocket.close(code=1011)
        return

    logger.info("ws connected from %s filters=%s", websocket.client, filters)

    try:
        snapshot = await service.rank(filters)
    except Exception:
        logger.exception("failed to build WebSocket snapshot; falling back to cached hub data")
        snapshot = hub.snapshot(filters)

    await websocket.send_json(
        _envelope(
            "snapshot",
            {
                "opportunities": [opportunity.as_payload() for opportunity in snapshot],
                "count": len(snapshot),
            },
            hub.sequence,
        )
    )

    subscription = hub.subscribe(filters)
    sender = asyncio.create_task(_send_loop(websocket, subscription, hub))
    try:
        while True:
            message = await websocket.receive_text()
            if message.strip().lower() == "ping":
                await websocket.send_json(
                    _envelope(
                        "heartbeat",
                        {"serverTime": datetime.now(UTC).isoformat()},
                        hub.sequence,
                    )
                )
    except WebSocketDisconnect:
        pass
    finally:
        hub.unsubscribe(subscription)
        sender.cancel()
        with suppress(asyncio.CancelledError):
            await sender
        logger.info("ws disconnected from %s", websocket.client)


async def _send_loop(
    websocket: WebSocket,
    subscription: HubSubscription,
    hub: OpportunityHub,
) -> None:
    try:
        while True:
            try:
                sequence, opportunity = await asyncio.wait_for(
                    subscription.queue.get(),
                    timeout=HEARTBEAT_SECONDS,
                )
            except TimeoutError:
                await websocket.send_json(
                    _envelope(
                        "heartbeat",
                        {"serverTime": datetime.now(UTC).isoformat()},
                        hub.sequence,
                    )
                )
                continue
            await websocket.send_json(
                _envelope("opportunity", opportunity.as_payload(), sequence)
            )
    except asyncio.CancelledError:
        raise
    except Exception:
        logger.debug("WebSocket sender stopped", exc_info=True)
