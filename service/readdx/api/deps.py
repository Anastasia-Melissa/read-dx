"""Зависимости FastAPI: сессия БД, исполнитель заданий, настройки."""

from __future__ import annotations

from collections.abc import Iterator

from starlette.requests import Request
from sqlalchemy.orm import Session

from readdx.config import Settings
from readdx.pipeline.runner import JobRunner


def get_session(request: Request) -> Iterator[Session]:
    session = request.app.state.session_factory()
    try:
        yield session
    finally:
        session.close()


def get_runner(request: Request) -> JobRunner:
    return request.app.state.runner


def get_app_settings(request: Request) -> Settings:
    return request.app.state.settings
