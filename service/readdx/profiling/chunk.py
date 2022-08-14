"""Профилирование одного фрагмента и слияние результатов.

Функция ``profile_chunk`` выполняется в отдельном процессе, поэтому она
определена на верхнем уровне модуля и принимает только сериализуемые аргументы.
"""

from __future__ import annotations

import csv
import sys
from dataclasses import dataclass

from readdx.profiling.accumulators import ColumnAccumulator, ProfileParams

# Поля внутри фрагмента могут быть очень длинными (многострочные тексты)
csv.field_size_limit(min(sys.maxsize, 2**31 - 1))


@dataclass
class ChunkProfile:
    rows: int
    columns: list[ColumnAccumulator]

    def merge(self, other: ChunkProfile) -> None:
        self.rows += other.rows
        if len(self.columns) != len(other.columns):
            raise ValueError("Несовпадающее число столбцов")
        for mine, theirs in zip(self.columns, other.columns):
            mine.merge(theirs)


def profile_chunk(path: str, column_count: int, has_header: bool, params: ProfileParams) -> ChunkProfile:
    """Читает фрагмент (UTF-8, RFC 4180) и строит накопители для всех столбцов.

    Лишние поля нерегулярной записи отбрасываются, недостающие считаются пропусками.
    """
    columns = [ColumnAccumulator.create(params) for _ in range(column_count)]
    markers = params.null_markers
    rows = 0
    with open(path, encoding="utf-8", newline="") as handle:
        reader = csv.reader(handle)
        if has_header:
            next(reader, None)
        for record in reader:
            rows += 1
            width = len(record)
            for i, accumulator in enumerate(columns):
                accumulator.add(record[i] if i < width else None, markers)
    return ChunkProfile(rows=rows, columns=columns)
