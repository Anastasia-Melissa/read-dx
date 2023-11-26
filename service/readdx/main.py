"""Точка входа HTTP-сервиса Read DX."""

from __future__ import annotations

import logging

from fastapi import FastAPI
from starlette.requests import Request
from starlette.responses import JSONResponse
from sqlalchemy import text

from readdx import __version__
from readdx.api.datasets import router as datasets_router
from readdx.config import Settings, get_settings
from readdx.db import init_schema, make_engine, make_session_factory
from readdx.pipeline.runner import JobRunner

log = logging.getLogger("readdx")


def create_app(settings: Settings | None = None, *, runner_factory=JobRunner) -> FastAPI:
    settings = settings or get_settings()

    app = FastAPI(
        title="Read DX",
        version=__version__,
        description="Предварительная обработка CSV-файлов большого объёма: разбор, сегментация, профилирование.",
    )

    @app.on_event("startup")
    def startup() -> None:
        settings.storage_dir.mkdir(parents=True, exist_ok=True)
        engine = make_engine(settings.database_url)
        init_schema(engine)
        session_factory = make_session_factory(engine)
        runner = runner_factory(settings, session_factory)
        interrupted = runner.recover_interrupted()
        if interrupted:
            log.warning("Помечено как прерванные заданий: %d", interrupted)

        app.state.settings = settings
        app.state.engine = engine
        app.state.session_factory = session_factory
        app.state.runner = runner

    @app.on_event("shutdown")
    def shutdown() -> None:
        app.state.runner.shutdown()
        app.state.engine.dispose()

    app.include_router(datasets_router, prefix="/datasets", tags=["datasets"])

    @app.get("/health", tags=["service"])
    def health(request: Request) -> JSONResponse:
        try:
            with request.app.state.engine.connect() as connection:
                connection.execute(text("SELECT 1"))
        except Exception as exc:  # noqa: BLE001
            return JSONResponse({"status": "degraded", "database": str(exc)}, status_code=503)
        return JSONResponse({"status": "ok", "version": __version__})

    return app


logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s [%(name)s] %(message)s")
app = create_app()
