"""Схемы запросов и ответов API."""

from __future__ import annotations

import uuid
from datetime import datetime, timezone
from typing import Dict, List, Optional

from pydantic import BaseModel, Field, validator

from readdx.models import ColumnProfile, Dataset

_DELIMITER_ALIASES = {"tab": "\t", "\\t": "\t", "comma": ",", "semicolon": ";", "pipe": "|"}


def normalize_delimiter(value: Optional[str]) -> Optional[str]:
    """Приводит разделитель к одному символу. Допускаются слова tab, comma, semicolon, pipe."""
    if value is None or value == "":
        return None
    alias = _DELIMITER_ALIASES.get(value.strip().lower())
    if alias:
        return alias
    if len(value) != 1 or value in "\r\n":
        raise ValueError("Разделитель должен быть одним символом или словом tab/comma/semicolon/pipe")
    return value


class ProcessingOptions(BaseModel):
    """Параметры обработки. Пустые значения означают «определить автоматически»."""

    chunk_size_mb: Optional[int] = Field(default=None, ge=1, le=4096)
    encoding: Optional[str] = Field(default=None, max_length=64)
    delimiter: Optional[str] = None
    has_header: Optional[bool] = None

    @validator("delimiter")
    def _check_delimiter(cls, value: Optional[str]) -> Optional[str]:
        return normalize_delimiter(value)

    @validator("encoding")
    def _check_encoding(cls, value: Optional[str]) -> Optional[str]:
        value = (value or "").strip()
        return value or None


class ImportRequest(ProcessingOptions):
    path: str = Field(..., description="Путь к файлу относительно каталога импорта (READDX_IMPORT_DIR)")


class DialectOut(BaseModel):
    encoding: Optional[str]
    delimiter: Optional[str]
    quote_char: Optional[str]
    escape_char: Optional[str]
    has_header: Optional[bool]


class DatasetOut(BaseModel):
    id: uuid.UUID
    original_name: str
    size_bytes: int
    status: str
    error: Optional[str]
    chunk_size_mb: int
    options: dict
    dialect: DialectOut
    column_count: Optional[int]
    row_count: Optional[int]
    irregular_row_count: Optional[int]
    chunk_count: Optional[int]
    split_millis: Optional[int]
    profile_millis: Optional[int]
    created_at: datetime
    started_at: Optional[datetime]
    finished_at: Optional[datetime]

    @validator("created_at", "started_at", "finished_at")
    def _ensure_utc(cls, value: Optional[datetime]) -> Optional[datetime]:
        # Некоторые СУБД (SQLite в тестах) теряют часовой пояс; в API время всегда с поясом
        if value is not None and value.tzinfo is None:
            return value.replace(tzinfo=timezone.utc)
        return value

    @classmethod
    def from_model(cls, d: Dataset) -> DatasetOut:
        return cls(
            id=d.id,
            original_name=d.original_name,
            size_bytes=d.size_bytes,
            status=d.status,
            error=d.error,
            chunk_size_mb=d.chunk_size_mb,
            options=d.options or {},
            dialect=DialectOut(
                encoding=d.encoding,
                delimiter=d.delimiter,
                quote_char=d.quote_char,
                escape_char=d.escape_char,
                has_header=d.has_header,
            ),
            column_count=d.column_count,
            row_count=d.row_count,
            irregular_row_count=d.irregular_row_count,
            chunk_count=d.chunk_count,
            split_millis=d.split_millis,
            profile_millis=d.profile_millis,
            created_at=d.created_at,
            started_at=d.started_at,
            finished_at=d.finished_at,
        )


class DatasetPage(BaseModel):
    items: List[DatasetOut]
    total: int
    limit: int
    offset: int


class ChunkOut(BaseModel):
    class Config:
        orm_mode = True

    index: int
    first_row: int
    row_count: int
    byte_size: int


# --------------------------------------------------------------------------- профиль


class MissingOut(BaseModel):
    count: int
    ratio: float


class DistinctOut(BaseModel):
    count: int
    exact: bool


class NumericOut(BaseModel):
    count: int
    min: Optional[float]
    max: Optional[float]
    mean: Optional[float]
    median: Optional[float]
    median_exact: Optional[bool]
    stddev: Optional[float]


class DatetimeOut(BaseModel):
    min: Optional[str]
    max: Optional[str]


class TopValueOut(BaseModel):
    value: str
    count: int


class LengthBucketOut(BaseModel):
    class Config:
        allow_population_by_field_name = True

    from_: int = Field(..., alias="from")
    to: int
    count: int


class LengthOut(BaseModel):
    min: Optional[int]
    max: Optional[int]
    mean: Optional[float]
    histogram: List[LengthBucketOut]


class CategoricalOut(BaseModel):
    top_values: List[TopValueOut]
    top_values_exact: bool
    length: LengthOut


class ColumnProfileOut(BaseModel):
    position: int
    name: str
    inferred_type: str
    type_confidence: float
    type_counts: Dict[str, int]
    total_count: int
    missing: MissingOut
    distinct: DistinctOut
    is_key_candidate: bool
    # Разделы заполняются только для подходящих типов столбца
    numeric: Optional[NumericOut] = None
    datetime: Optional[DatetimeOut] = None
    categorical: Optional[CategoricalOut] = None

    @classmethod
    def from_model(cls, c: ColumnProfile) -> ColumnProfileOut:
        numeric = datetime_ = categorical = None
        if c.inferred_type in ("integer", "float"):
            numeric = NumericOut(
                count=c.numeric_count,
                min=c.numeric_min,
                max=c.numeric_max,
                mean=c.numeric_mean,
                median=c.numeric_median,
                median_exact=c.median_is_exact,
                stddev=c.numeric_stddev,
            )
        elif c.inferred_type == "datetime":
            datetime_ = DatetimeOut(min=c.datetime_min, max=c.datetime_max)
        elif c.inferred_type in ("string", "boolean"):
            categorical = CategoricalOut(
                top_values=[TopValueOut(**v) for v in c.top_values or []],
                top_values_exact=c.top_values_exact,
                length=LengthOut(
                    min=c.length_min,
                    max=c.length_max,
                    mean=c.length_mean,
                    histogram=[LengthBucketOut(**b) for b in c.length_histogram or []],
                ),
            )
        return cls(
            position=c.position,
            name=c.name,
            inferred_type=c.inferred_type,
            type_confidence=c.type_confidence,
            type_counts=c.type_counts or {},
            total_count=c.total_count,
            missing=MissingOut(count=c.null_count, ratio=c.null_ratio),
            distinct=DistinctOut(count=c.distinct_count, exact=c.distinct_is_exact),
            is_key_candidate=c.is_key_candidate,
            numeric=numeric,
            datetime=datetime_,
            categorical=categorical,
        )


class ProfileOut(BaseModel):
    dataset_id: uuid.UUID
    row_count: int
    column_count: int
    key_candidates: List[str]
    columns: List[ColumnProfileOut]
