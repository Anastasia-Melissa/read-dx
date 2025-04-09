"""Эндпоинты для работы с наборами данных."""

from __future__ import annotations

import shutil
import uuid
from pathlib import Path, PurePath
from typing import List, Optional

from fastapi import APIRouter, Depends, File, Form, HTTPException, Query, UploadFile
from starlette import status
from starlette.responses import FileResponse
from pydantic import ValidationError
from sqlalchemy.orm import Session

from readdx.api.deps import get_app_settings, get_runner, get_session
from readdx.config import Settings
from readdx.models import Chunk, Dataset, DatasetStatus
from readdx.pipeline.runner import JobRunner, dataset_dir
from readdx.schemas import (
    ChunkOut,
    ColumnProfileOut,
    DatasetOut,
    DatasetPage,
    ImportRequest,
    ProcessingOptions,
    ProfileOut,
)

router = APIRouter()

_COPY_BUFFER = 8 * 1024 * 1024


def _get_dataset(session: Session, dataset_id: uuid.UUID) -> Dataset:
    dataset = session.query(Dataset).get(dataset_id)
    if dataset is None:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Набор данных не найден")
    return dataset


def _safe_name(raw: str | None) -> str:
    # Из имени, присланного клиентом, берём только последнюю часть пути
    name = PurePath((raw or "").replace("\\", "/")).name.strip()
    return (name or "upload.csv")[:255]


def _overrides(options: ProcessingOptions) -> dict:
    return {
        key: value
        for key, value in {
            "encoding": options.encoding,
            "delimiter": options.delimiter,
            "has_header": options.has_header,
        }.items()
        if value is not None
    }


def _register(
    session: Session,
    runner: JobRunner,
    settings: Settings,
    *,
    dataset_id: uuid.UUID,
    name: str,
    source: Path,
    owns_source: bool,
    options: ProcessingOptions,
) -> DatasetOut:
    dataset = Dataset(
        id=dataset_id,
        original_name=name,
        source_path=str(source),
        owns_source=owns_source,
        size_bytes=source.stat().st_size,
        status=DatasetStatus.PENDING.value,
        chunk_size_mb=options.chunk_size_mb or settings.default_chunk_size_mb,
        options=_overrides(options),
    )
    session.add(dataset)
    session.commit()
    runner.submit(dataset.id)
    return DatasetOut.from_model(dataset)


@router.post("", status_code=status.HTTP_202_ACCEPTED, response_model=DatasetOut)
def upload_dataset(
    session: Session = Depends(get_session),
    runner: JobRunner = Depends(get_runner),
    settings: Settings = Depends(get_app_settings),
    file: UploadFile = File(..., description="CSV-файл"),
    chunk_size_mb: Optional[int] = Form(None),
    encoding: Optional[str] = Form(None),
    delimiter: Optional[str] = Form(None),
    has_header: Optional[bool] = Form(None),
) -> DatasetOut:
    """Загружает файл и ставит его в очередь на обработку."""
    try:
        options = ProcessingOptions(
            chunk_size_mb=chunk_size_mb, encoding=encoding, delimiter=delimiter, has_header=has_header
        )
    except ValidationError as exc:
        raise HTTPException(status.HTTP_422_UNPROCESSABLE_ENTITY, exc.errors()) from exc

    dataset_id = uuid.uuid4()
    target_dir = dataset_dir(settings.storage_dir, dataset_id)
    target_dir.mkdir(parents=True, exist_ok=False)
    target = target_dir / "source.csv"
    try:
        with target.open("wb") as out:
            copied = 0
            while True:
                read_size = _COPY_BUFFER
                if settings.max_upload_bytes is not None:
                    read_size = min(read_size, settings.max_upload_bytes - copied + 1)
                block = file.file.read(read_size)
                if not block:
                    break
                copied += len(block)
                if settings.max_upload_bytes is not None and copied > settings.max_upload_bytes:
                    raise HTTPException(
                        status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
                        f"Размер файла превышает лимит {settings.max_upload_bytes} байт",
                    )
                out.write(block)
    except Exception:
        shutil.rmtree(target_dir, ignore_errors=True)
        raise
    finally:
        file.file.close()

    if target.stat().st_size == 0:
        shutil.rmtree(target_dir, ignore_errors=True)
        raise HTTPException(status.HTTP_422_UNPROCESSABLE_ENTITY, "Файл пуст")

    return _register(
        session,
        runner,
        settings,
        dataset_id=dataset_id,
        name=_safe_name(file.filename),
        source=target,
        owns_source=True,
        options=options,
    )


@router.post("/import", status_code=status.HTTP_202_ACCEPTED, response_model=DatasetOut)
def import_dataset(request: ImportRequest, session: Session = Depends(get_session), runner: JobRunner = Depends(get_runner), settings: Settings = Depends(get_app_settings)) -> DatasetOut:
    """Регистрирует файл, уже лежащий на сервере в каталоге импорта, без копирования."""
    if settings.import_dir is None:
        raise HTTPException(status.HTTP_403_FORBIDDEN, "Импорт по пути отключён (не задан READDX_IMPORT_DIR)")
    root = settings.import_dir.resolve()
    source = (root / request.path).resolve()
    if root != source and root not in source.parents:
        raise HTTPException(status.HTTP_403_FORBIDDEN, "Путь выходит за пределы каталога импорта")
    if not source.is_file():
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Файл не найден")
    if source.stat().st_size == 0:
        raise HTTPException(status.HTTP_422_UNPROCESSABLE_ENTITY, "Файл пуст")

    return _register(
        session,
        runner,
        settings,
        dataset_id=uuid.uuid4(),
        name=source.name,
        source=source,
        owns_source=False,
        options=request,
    )


@router.get("", response_model=DatasetPage)
def list_datasets(
    session: Session = Depends(get_session),
    limit: int = Query(50, ge=1, le=200),
    offset: int = Query(0, ge=0),
    status_filter: Optional[DatasetStatus] = Query(None, alias="status"),
) -> DatasetPage:
    query = session.query(Dataset)
    if status_filter is not None:
        query = query.filter(Dataset.status == status_filter.value)
    total = query.count()
    rows = query.order_by(Dataset.created_at.desc()).limit(limit).offset(offset).all()
    return DatasetPage(items=[DatasetOut.from_model(d) for d in rows], total=total, limit=limit, offset=offset)


@router.get("/{dataset_id}", response_model=DatasetOut)
def get_dataset(dataset_id: uuid.UUID, session: Session = Depends(get_session)) -> DatasetOut:
    return DatasetOut.from_model(_get_dataset(session, dataset_id))


@router.get("/{dataset_id}/profile", response_model=ProfileOut)
def get_profile(dataset_id: uuid.UUID, session: Session = Depends(get_session)) -> ProfileOut:
    dataset = _get_dataset(session, dataset_id)
    if dataset.status != DatasetStatus.COMPLETED.value:
        raise HTTPException(
            status.HTTP_409_CONFLICT,
            f"Профиль ещё не готов: текущий статус «{dataset.status}»",
        )
    columns = [ColumnProfileOut.from_model(c) for c in dataset.columns]
    return ProfileOut(
        dataset_id=dataset.id,
        row_count=dataset.row_count or 0,
        column_count=dataset.column_count or 0,
        key_candidates=[c.name for c in columns if c.is_key_candidate],
        columns=columns,
    )


@router.get("/{dataset_id}/chunks", response_model=List[ChunkOut])
def list_chunks(dataset_id: uuid.UUID, session: Session = Depends(get_session)) -> List[ChunkOut]:
    dataset = _get_dataset(session, dataset_id)
    return [ChunkOut.from_orm(c) for c in dataset.chunks]


@router.get("/{dataset_id}/chunks/{index}/download")
def download_chunk(dataset_id: uuid.UUID, index: int, session: Session = Depends(get_session)) -> FileResponse:
    _get_dataset(session, dataset_id)
    chunk = session.query(Chunk).filter(Chunk.dataset_id == dataset_id, Chunk.index == index).first()
    if chunk is None or not Path(chunk.path).is_file():
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Фрагмент не найден")
    return FileResponse(chunk.path, media_type="text/csv; charset=utf-8", filename=f"{dataset_id}-{Path(chunk.path).name}")


@router.delete("/{dataset_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_dataset(dataset_id: uuid.UUID, session: Session = Depends(get_session), settings: Settings = Depends(get_app_settings)) -> None:
    dataset = _get_dataset(session, dataset_id)
    if dataset.status in {s.value for s in DatasetStatus.active()}:
        raise HTTPException(status.HTTP_409_CONFLICT, "Нельзя удалить набор во время обработки")
    session.delete(dataset)
    session.commit()
    # Удаляются фрагменты и загруженный файл; импортированный исходник не трогаем
    shutil.rmtree(dataset_dir(settings.storage_dir, dataset_id), ignore_errors=True)
