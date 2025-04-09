"""Настройки сервиса. Все параметры задаются переменными окружения с префиксом READDX_."""

from __future__ import annotations

import os
from functools import lru_cache
from pathlib import Path

from pydantic import BaseSettings, Field
from typing import List, Optional

_SERVICE_ROOT = Path(__file__).resolve().parent.parent

# Значения, которые считаются пропуском (сравнение после strip, без учёта регистра)
DEFAULT_NULL_MARKERS = ["", "na", "n/a", "nan", "null", "none", "nil", "-", "--", "?", "#n/a"]


class Settings(BaseSettings):
    class Config:
        env_prefix = "READDX_"
        env_file = ".env"
        extra = "ignore"

    database_url: str = "postgresql+psycopg2://readdx:readdx@localhost:5432/readdx"

    # Каталог, где хранятся загруженные файлы и фрагменты
    storage_dir: Path = _SERVICE_ROOT / "var" / "storage"
    # Каталог, файлы из которого можно регистрировать без загрузки по HTTP.
    # Если не задан, импорт по пути отключён.
    import_dir: Optional[Path] = None
    # Максимальный размер загружаемого файла в байтах; None — без ограничения.
    max_upload_bytes: Optional[int] = Field(default=None, ge=1)

    # Модуль сегментации на Java
    java_bin: str = "java"
    java_opts: str = "-Xmx512m"
    splitter_jar: Path = _SERVICE_ROOT.parent / "splitter" / "target" / "read-dx-splitter.jar"

    default_chunk_size_mb: int = Field(default=64, ge=1, le=4096)
    max_concurrent_jobs: int = Field(default=2, ge=1)
    profile_workers: int = Field(default=max(1, (os.cpu_count() or 2) - 1), ge=1)

    # Параметры профилирования
    type_threshold: float = Field(default=0.95, gt=0.5, le=1.0)
    exact_distinct_limit: int = Field(default=50_000, ge=100)
    top_values_limit: int = Field(default=10, ge=1, le=1000)
    top_values_capacity: int = Field(default=5_000, ge=100)
    median_sample_size: int = Field(default=10_000, ge=100)
    null_markers: List[str] = list(DEFAULT_NULL_MARKERS)


@lru_cache
def get_settings() -> Settings:
    return Settings()
