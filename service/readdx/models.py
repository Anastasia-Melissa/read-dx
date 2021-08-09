"""ORM-модели: набор данных, его фрагменты и профили столбцов."""

from __future__ import annotations

import enum
import uuid
from datetime import datetime, timezone

from sqlalchemy import (
    JSON,
    BigInteger,
    Boolean,
    DateTime,
    Float,
    ForeignKey,
    Integer,
    String,
    Text,
    UniqueConstraint,
    Column,
    CHAR,
)
from sqlalchemy.dialects.postgresql import JSONB, UUID
from sqlalchemy.orm import relationship
from sqlalchemy.types import TypeDecorator

from readdx.db import Base


class GUID(TypeDecorator):
    """UUID PostgreSQL с совместимым хранением в SQLite."""

    impl = CHAR

    def load_dialect_impl(self, dialect):
        return dialect.type_descriptor(UUID(as_uuid=True) if dialect.name == "postgresql" else CHAR(32))

    def process_bind_param(self, value, dialect):
        if value is None:
            return None
        value = value if isinstance(value, uuid.UUID) else uuid.UUID(str(value))
        return value if dialect.name == "postgresql" else value.hex

    def process_result_value(self, value, dialect):
        return value if value is None or isinstance(value, uuid.UUID) else uuid.UUID(value)


# В PostgreSQL храним JSON как JSONB, в остальных СУБД (тесты на SQLite) — как обычный JSON
JsonType = JSON().with_variant(JSONB(), "postgresql")


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


class DatasetStatus(str, enum.Enum):
    PENDING = "pending"  # поставлен в очередь
    SPLITTING = "splitting"  # разбор и сегментация (модуль на Java)
    PROFILING = "profiling"  # вычисление характеристик столбцов
    COMPLETED = "completed"
    FAILED = "failed"

    @classmethod
    def active(cls) -> tuple[DatasetStatus, ...]:
        return cls.PENDING, cls.SPLITTING, cls.PROFILING


class Dataset(Base):
    __tablename__ = "datasets"

    id = Column(GUID(), primary_key=True, default=uuid.uuid4)
    original_name = Column(String(512), nullable=False)
    source_path = Column(Text, nullable=False)
    # True — файл загружен через API и принадлежит сервису (удаляется вместе с набором)
    owns_source = Column(Boolean, default=True, nullable=False)
    size_bytes = Column(BigInteger, nullable=False)

    status = Column(String(16), default=DatasetStatus.PENDING.value, index=True, nullable=False)
    error = Column(Text)

    # Параметры запуска: размер фрагмента и явные переопределения формата
    chunk_size_mb = Column(Integer, nullable=False)
    options = Column(JsonType, default=dict, nullable=False)

    # Определённый формат
    encoding = Column(String(64))
    delimiter = Column(String(4))
    quote_char = Column(String(4))
    escape_char = Column(String(4))
    has_header = Column(Boolean)

    # Итоги сегментации
    column_count = Column(Integer)
    row_count = Column(BigInteger)
    irregular_row_count = Column(BigInteger)
    chunk_count = Column(Integer)
    split_millis = Column(BigInteger)
    profile_millis = Column(BigInteger)

    created_at = Column(DateTime(timezone=True), default=utcnow, nullable=False)
    started_at = Column(DateTime(timezone=True))
    finished_at = Column(DateTime(timezone=True))

    chunks = relationship(
        "Chunk",
        back_populates="dataset",
        cascade="all, delete-orphan",
        order_by="Chunk.index",
    )
    columns = relationship(
        "ColumnProfile",
        back_populates="dataset",
        cascade="all, delete-orphan",
        order_by="ColumnProfile.position",
    )


class Chunk(Base):
    __tablename__ = "chunks"
    __table_args__ = (UniqueConstraint("dataset_id", "index"),)

    id = Column(Integer, primary_key=True, autoincrement=True)
    dataset_id = Column(ForeignKey("datasets.id", ondelete="CASCADE"), index=True, nullable=False)
    index = Column(Integer, nullable=False)
    path = Column(Text, nullable=False)
    first_row = Column(BigInteger, nullable=False)
    row_count = Column(BigInteger, nullable=False)
    byte_size = Column(BigInteger, nullable=False)

    dataset = relationship("Dataset", back_populates="chunks")


class ColumnProfile(Base):
    __tablename__ = "column_profiles"
    __table_args__ = (UniqueConstraint("dataset_id", "position"),)

    id = Column(Integer, primary_key=True, autoincrement=True)
    dataset_id = Column(ForeignKey("datasets.id", ondelete="CASCADE"), index=True, nullable=False)
    position = Column(Integer, nullable=False)
    name = Column(Text, nullable=False)

    inferred_type = Column(String(16), nullable=False)
    type_confidence = Column(Float, nullable=False)
    type_counts = Column(JsonType, default=dict, nullable=False)

    total_count = Column(BigInteger, nullable=False)
    null_count = Column(BigInteger, nullable=False)
    null_ratio = Column(Float, nullable=False)

    distinct_count = Column(BigInteger, nullable=False)
    distinct_is_exact = Column(Boolean, nullable=False)
    is_key_candidate = Column(Boolean, default=False, nullable=False)

    numeric_count = Column(BigInteger, default=0, nullable=False)
    numeric_min = Column(Float)
    numeric_max = Column(Float)
    numeric_mean = Column(Float)
    numeric_median = Column(Float)
    numeric_stddev = Column(Float)
    median_is_exact = Column(Boolean)

    datetime_min = Column(String(64))
    datetime_max = Column(String(64))

    top_values = Column(JsonType, default=list, nullable=False)
    top_values_exact = Column(Boolean, default=True, nullable=False)

    length_min = Column(Integer)
    length_max = Column(Integer)
    length_mean = Column(Float)
    length_histogram = Column(JsonType, default=list, nullable=False)

    dataset = relationship("Dataset", back_populates="columns")
