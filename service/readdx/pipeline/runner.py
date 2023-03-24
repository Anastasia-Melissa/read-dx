"""Выполнение заданий обработки наборов данных в фоне.

Задания выполняются в пуле потоков (``max_concurrent_jobs``), а профилирование
фрагментов — в общем пуле процессов (``profile_workers``), чтобы обойти GIL.
"""

from __future__ import annotations

import logging
import multiprocessing
import shutil
import time
import uuid
from concurrent.futures import Executor, Future, ProcessPoolExecutor, ThreadPoolExecutor, as_completed
from contextlib import closing
from pathlib import Path

from sqlalchemy import delete, update
from sqlalchemy.orm import Session, sessionmaker

from readdx.config import Settings
from readdx.models import Chunk, ColumnProfile, Dataset, DatasetStatus, utcnow
from readdx.pipeline.splitter import Manifest, SplitOptions, run_splitter
from readdx.profiling.accumulators import ProfileParams
from readdx.profiling.chunk import ChunkProfile, profile_chunk

log = logging.getLogger(__name__)

# Ограничение длины сообщения об ошибке, сохраняемого в БД
_MAX_ERROR_LENGTH = 4000


def dataset_dir(storage_dir: Path, dataset_id: uuid.UUID) -> Path:
    return storage_dir / "datasets" / str(dataset_id)


def chunks_dir(storage_dir: Path, dataset_id: uuid.UUID) -> Path:
    return dataset_dir(storage_dir, dataset_id) / "chunks"


class JobRunner:
    def __init__(
        self,
        settings: Settings,
        session_factory: sessionmaker[Session],
        *,
        profile_executor: Executor | None = None,
    ) -> None:
        self._settings = settings
        self._sessions = session_factory
        self._jobs = ThreadPoolExecutor(max_workers=settings.max_concurrent_jobs, thread_name_prefix="readdx-job")
        # spawn вместо fork: в процессе уже есть потоки, а fork с потоками небезопасен
        self._profilers = profile_executor or ProcessPoolExecutor(
            max_workers=settings.profile_workers,
            mp_context=multiprocessing.get_context("spawn"),
        )
        self._params = ProfileParams(
            null_markers=frozenset(m.strip().lower() for m in settings.null_markers),
            exact_distinct_limit=settings.exact_distinct_limit,
            top_values_capacity=settings.top_values_capacity,
            median_sample_size=settings.median_sample_size,
        )

    # ------------------------------------------------------------------ жизненный цикл

    def recover_interrupted(self) -> int:
        """Помечает как неудачные задания, прерванные перезапуском сервиса."""
        with closing(self._sessions()) as session:
            result = session.execute(
                update(Dataset)
                .where(Dataset.status.in_([s.value for s in DatasetStatus.active()]))
                .values(
                    status=DatasetStatus.FAILED.value,
                    error="Обработка прервана перезапуском сервиса",
                    finished_at=utcnow(),
                )
            )
            session.commit()
            return result.rowcount or 0

    def shutdown(self) -> None:
        self._jobs.shutdown(wait=False)
        self._profilers.shutdown(wait=False)

    def submit(self, dataset_id: uuid.UUID) -> Future:
        return self._jobs.submit(self.process, dataset_id)

    # ------------------------------------------------------------------ обработка

    def process(self, dataset_id: uuid.UUID) -> None:
        """Полный цикл обработки одного набора. Исключения не пробрасываются."""
        try:
            self._process(dataset_id)
        except Exception as exc:  # noqa: BLE001 — любая ошибка должна попасть в статус набора
            log.exception("Обработка набора %s завершилась ошибкой", dataset_id)
            self._fail(dataset_id, exc)

    def _process(self, dataset_id: uuid.UUID) -> None:
        settings = self._settings

        with closing(self._sessions()) as session:
            dataset = session.query(Dataset).get(dataset_id)
            if dataset is None:
                log.warning("Набор %s удалён до начала обработки", dataset_id)
                return
            dataset.status = DatasetStatus.SPLITTING.value
            dataset.started_at = utcnow()
            dataset.error = None
            session.commit()
            source = Path(dataset.source_path)
            opts = dataset.options or {}
            split_options = SplitOptions(
                chunk_size_mb=dataset.chunk_size_mb,
                encoding=opts.get("encoding"),
                delimiter=opts.get("delimiter"),
                has_header=opts.get("has_header"),
            )

        # 1–2. Разбор и сегментация — модуль на Java
        output_dir = chunks_dir(settings.storage_dir, dataset_id)
        if output_dir.exists():
            shutil.rmtree(output_dir)
        output_dir.parent.mkdir(parents=True, exist_ok=True)

        log.info("Набор %s: сегментация %s", dataset_id, source)
        manifest = run_splitter(
            java_bin=settings.java_bin,
            java_opts=settings.java_opts,
            jar=settings.splitter_jar,
            source=source,
            output_dir=output_dir,
            options=split_options,
        )
        self._save_manifest(dataset_id, manifest)

        # 3. Профилирование фрагментов параллельно в пуле процессов
        log.info("Набор %s: профилирование %d фрагментов", dataset_id, len(manifest.chunks))
        started = time.monotonic()
        merged = self._profile(manifest)
        profile_millis = int((time.monotonic() - started) * 1000)
        self._save_profiles(dataset_id, manifest, merged, profile_millis)
        log.info("Набор %s: обработка завершена", dataset_id)

    def _profile(self, manifest: Manifest) -> ChunkProfile | None:
        if not manifest.chunks or not manifest.columns:
            return None
        futures = [
            self._profilers.submit(
                profile_chunk, str(chunk.path), len(manifest.columns), manifest.chunk_has_header, self._params
            )
            for chunk in manifest.chunks
        ]
        merged: ChunkProfile | None = None
        try:
            # Сливаем по мере готовности, чтобы не держать в памяти все результаты сразу
            for future in as_completed(futures):
                partial = future.result()
                if merged is None:
                    merged = partial
                else:
                    merged.merge(partial)
        except BaseException:
            for future in futures:
                future.cancel()
            raise
        return merged

    # ------------------------------------------------------------------ сохранение

    def _save_manifest(self, dataset_id: uuid.UUID, manifest: Manifest) -> None:
        with closing(self._sessions()) as session:
            dataset = session.query(Dataset).get(dataset_id)
            if dataset is None:
                raise RuntimeError("Набор удалён во время обработки")
            dataset.encoding = manifest.encoding
            dataset.delimiter = manifest.delimiter
            dataset.quote_char = manifest.quote_char
            dataset.escape_char = manifest.escape_char
            dataset.has_header = manifest.has_header
            dataset.column_count = len(manifest.columns)
            dataset.row_count = manifest.total_rows
            dataset.irregular_row_count = manifest.irregular_rows
            dataset.chunk_count = len(manifest.chunks)
            dataset.split_millis = manifest.elapsed_millis
            dataset.status = DatasetStatus.PROFILING.value

            session.execute(delete(Chunk).where(Chunk.dataset_id == dataset_id))
            session.add_all(
                Chunk(
                    dataset_id=dataset_id,
                    index=c.index,
                    path=str(c.path),
                    first_row=c.first_row,
                    row_count=c.row_count,
                    byte_size=c.byte_size,
                )
                for c in manifest.chunks
            )
            session.commit()

    def _save_profiles(
        self, dataset_id: uuid.UUID, manifest: Manifest, merged: ChunkProfile | None, profile_millis: int
    ) -> None:
        settings = self._settings
        with closing(self._sessions()) as session:
            dataset = session.query(Dataset).get(dataset_id)
            if dataset is None:
                raise RuntimeError("Набор удалён во время обработки")

            session.execute(delete(ColumnProfile).where(ColumnProfile.dataset_id == dataset_id))
            if merged is not None:
                if merged.rows != manifest.total_rows:
                    log.warning(
                        "Набор %s: прочитано %d записей, а в манифесте %d",
                        dataset_id,
                        merged.rows,
                        manifest.total_rows,
                    )
                if len(manifest.columns) != len(merged.columns):
                    raise ValueError("Несовпадающее число столбцов")
                for position, (name, accumulator) in enumerate(zip(manifest.columns, merged.columns)):
                    values = accumulator.finalize(
                        threshold=settings.type_threshold, top_limit=settings.top_values_limit
                    )
                    session.add(ColumnProfile(dataset_id=dataset_id, position=position, name=name, **values))

            dataset.profile_millis = profile_millis
            dataset.status = DatasetStatus.COMPLETED.value
            dataset.finished_at = utcnow()
            session.commit()

    def _fail(self, dataset_id: uuid.UUID, exc: BaseException) -> None:
        message = str(exc) or exc.__class__.__name__
        try:
            with closing(self._sessions()) as session:
                exists = session.query(Dataset.id).filter(Dataset.id == dataset_id).scalar()
                if exists is None:
                    return
                session.execute(
                    update(Dataset)
                    .where(Dataset.id == dataset_id)
                    .values(
                        status=DatasetStatus.FAILED.value,
                        error=message[:_MAX_ERROR_LENGTH],
                        finished_at=utcnow(),
                    )
                )
                session.commit()
        except Exception:  # noqa: BLE001
            log.exception("Не удалось сохранить статус ошибки для набора %s", dataset_id)
