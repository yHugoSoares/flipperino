import asyncio
import logging
import time
from collections.abc import AsyncIterator, Awaitable, Callable
from contextlib import asynccontextmanager, suppress
from typing import Literal

from fastapi import FastAPI, Request, Response
from pydantic import BaseModel
from sqlalchemy.ext.asyncio import AsyncEngine
from starlette.middleware.trustedhost import TrustedHostMiddleware

from .api.routes import router
from .collector.client import HypixelAuctionsClient
from .collector.loop import run_collector_forever
from .collector.repository import SqlCollectorRepository
from .collector.service import CollectorService
from .config import get_settings
from .db import build_engine, build_session_factory
from .maintenance.loop import run_cleanup_forever
from .maintenance.service import CleanupService
from .normalizer.loop import run_normalizer_forever
from .normalizer.repository import SqlNormalizerRepository
from .normalizer.service import NormalizerService
from .opportunities.hub import OpportunityHub
from .opportunities.loop import run_ranking_forever
from .opportunities.repository import SqlOpportunityRepository
from .opportunities.service import OpportunityService
from .valuation.repository import SqlValuationRepository
from .valuation.service import ValuationService

logger = logging.getLogger(__name__)


class HealthResponse(BaseModel):
    status: Literal["ok"]
    service: str
    version: str


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncIterator[None]:
    settings = get_settings()
    logging.basicConfig(
        level=settings.log_level.upper(),
        format="%(asctime)s %(levelname)s %(name)s %(message)s",
    )
    logger.info(
        "starting %s %s (%s)",
        settings.service_name,
        settings.service_version,
        settings.env,
    )

    stop_event = asyncio.Event()
    tasks: list[asyncio.Task[None]] = []
    client: HypixelAuctionsClient | None = None
    engine: AsyncEngine | None = None
    app.state.hub = None
    app.state.opportunity_service = None
    app.state.engine = None
    app.state.ws_connections = 0

    if settings.database_url:
        engine = build_engine(settings)
        sessions = build_session_factory(engine)
        app.state.engine = engine

        valuation_service = ValuationService(SqlValuationRepository(sessions))
        hub = OpportunityHub()
        opportunity_service = OpportunityService(
            SqlOpportunityRepository(sessions),
            valuation_service,
            hub=hub,
            ttl_minutes=settings.valuation_ttl_minutes,
            valuation_limit=settings.ranking_valuation_limit,
            publish_limit=settings.ranking_publish_limit,
        )
        app.state.valuation_service = valuation_service
        app.state.opportunity_service = opportunity_service
        app.state.hub = hub

        if settings.collector_enabled:
            client = HypixelAuctionsClient(
                base_url=settings.collector_base_url,
                user_agent=settings.collector_user_agent,
                api_key=settings.hypixel_api_key,
            )
            collector = CollectorService(
                client,
                SqlCollectorRepository(sessions),
                max_pages=settings.collector_max_pages,
                page_delay=settings.collector_page_delay_seconds,
            )
            tasks.append(
                asyncio.create_task(
                    run_collector_forever(
                        collector,
                        interval_seconds=settings.collector_interval_seconds,
                        stop_event=stop_event,
                    ),
                    name="flipperino-collector",
                )
            )

            normalizer = NormalizerService(SqlNormalizerRepository(sessions))
            tasks.append(
                asyncio.create_task(
                    run_normalizer_forever(
                        normalizer,
                        batch_size=settings.normalizer_batch_size,
                        idle_interval_seconds=settings.normalizer_interval_seconds,
                        stop_event=stop_event,
                    ),
                    name="flipperino-normalizer",
                )
            )

            tasks.append(
                asyncio.create_task(
                    run_ranking_forever(
                        opportunity_service,
                        interval_seconds=settings.ranking_interval_seconds,
                        stop_event=stop_event,
                    ),
                    name="flipperino-ranking",
                )
            )

            cleanup = CleanupService(sessions)
            tasks.append(
                asyncio.create_task(
                    run_cleanup_forever(
                        cleanup,
                        retention_days=settings.retention_days,
                        interval_hours=settings.cleanup_interval_hours,
                        stop_event=stop_event,
                    ),
                    name="flipperino-cleanup",
                )
            )
            logger.info(
                "pipeline started: collector %ss, normalizer batch %s, ranking %ss, retention %sd",
                settings.collector_interval_seconds,
                settings.normalizer_batch_size,
                settings.ranking_interval_seconds,
                settings.retention_days,
            )
    else:
        logger.warning("FLIPPERINO_DATABASE_URL is unset; API data endpoints will return 503")

    try:
        yield
    finally:
        stop_event.set()
        for task in tasks:
            task.cancel()
        for task in tasks:
            with suppress(asyncio.CancelledError):
                await task
        if client is not None:
            await client.aclose()
        if engine is not None:
            await engine.dispose()

    logger.info("stopping %s", settings.service_name)


def create_app() -> FastAPI:
    settings = get_settings()
    app = FastAPI(
        title="Flipperino API",
        version=settings.service_version,
        description="Auction data, valuations, and the ranked opportunity feed.",
        lifespan=lifespan,
    )
    app.add_middleware(
        TrustedHostMiddleware,
        allowed_hosts=settings.allowed_host_list(),
    )
    app.include_router(router)

    @app.middleware("http")
    async def log_requests(
        request: Request,
        call_next: Callable[[Request], Awaitable[Response]],
    ) -> Response:
        started = time.perf_counter()
        try:
            response = await call_next(request)
        except Exception:
            logger.exception("request failed: %s %s", request.method, request.url.path)
            raise
        response.headers.setdefault("X-Content-Type-Options", "nosniff")
        response.headers.setdefault("X-Frame-Options", "DENY")
        response.headers.setdefault("Referrer-Policy", "no-referrer")
        response.headers.setdefault("Cache-Control", "no-store")
        elapsed_ms = (time.perf_counter() - started) * 1000.0
        level = (
            logging.DEBUG
            if request.url.path in {"/healthz", "/readyz"}
            else logging.INFO
        )
        logger.log(
            level,
            "%s %s -> %s (%.1fms)",
            request.method,
            request.url.path,
            response.status_code,
            elapsed_ms,
        )
        return response

    @app.get("/healthz", response_model=HealthResponse, tags=["system"])
    def healthz() -> HealthResponse:
        settings = get_settings()
        return HealthResponse(
            status="ok",
            service=settings.service_name,
            version=settings.service_version,
        )

    return app


app = create_app()
