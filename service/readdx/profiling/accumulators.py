"""Сливаемые накопители характеристик одного столбца.

Каждый накопитель умеет:
  * ``add`` — учесть одно значение;
  * ``merge`` — объединиться с накопителем, построенным по другому фрагменту.

Результат слияния не зависит от порядка фрагментов (кроме случайной выборки
для медианы, которая и так приближённая).
"""

from __future__ import annotations

import math
import random
import statistics
from collections import Counter
from dataclasses import dataclass, field
from datetime import datetime

from readdx.profiling.hll import HyperLogLog, hash64
from readdx.profiling.inference import Kind, classify, decide_type


@dataclass(frozen=True)
class ProfileParams:
    """Параметры профилирования, передаваемые в рабочие процессы."""

    null_markers: frozenset[str]
    exact_distinct_limit: int = 50_000
    top_values_capacity: int = 5_000
    median_sample_size: int = 10_000


# --------------------------------------------------------------------------- числовые


@dataclass
class NumericStats:
    """Минимум, максимум, среднее и дисперсия по алгоритму Уэлфорда."""

    count: int = 0
    mean: float = 0.0
    m2: float = 0.0
    minimum: float = math.inf
    maximum: float = -math.inf

    def add(self, x: float) -> None:
        self.count += 1
        delta = x - self.mean
        self.mean += delta / self.count
        self.m2 += delta * (x - self.mean)
        if x < self.minimum:
            self.minimum = x
        if x > self.maximum:
            self.maximum = x

    def merge(self, other: NumericStats) -> None:
        # Параллельная формула Чана для объединения дисперсий
        if other.count == 0:
            return
        if self.count == 0:
            self.count, self.mean, self.m2 = other.count, other.mean, other.m2
            self.minimum, self.maximum = other.minimum, other.maximum
            return
        n = self.count + other.count
        delta = other.mean - self.mean
        self.mean += delta * other.count / n
        self.m2 += other.m2 + delta * delta * self.count * other.count / n
        self.count = n
        self.minimum = min(self.minimum, other.minimum)
        self.maximum = max(self.maximum, other.maximum)

    @property
    def stddev(self) -> float | None:
        # Выборочное стандартное отклонение (с поправкой Бесселя)
        if self.count < 2:
            return 0.0 if self.count == 1 else None
        return math.sqrt(self.m2 / (self.count - 1))


@dataclass
class Reservoir:
    """Равномерная случайная выборка фиксированного размера (алгоритм R).

    Пока значений не больше ``capacity``, выборка содержит их все и медиана точна.
    """

    capacity: int
    seen: int = 0
    items: list[float] = field(default_factory=list)

    def add(self, x: float) -> None:
        self.seen += 1
        if len(self.items) < self.capacity:
            self.items.append(x)
            return
        j = random.randrange(self.seen)
        if j < self.capacity:
            self.items[j] = x

    def merge(self, other: Reservoir) -> None:
        if other.seen == 0:
            return
        if self.seen == 0:
            self.seen, self.items = other.seen, list(other.items)
            return
        total = self.seen + other.seen
        if len(self.items) + len(other.items) <= self.capacity and self.is_exact and other.is_exact:
            self.items.extend(other.items)
            self.seen = total
            return
        # Каждая выборка представляет свою часть данных пропорционально числу просмотренных значений
        take_mine = sum(1 for _ in range(self.capacity) if random.random() < self.seen / total)
        take_mine = min(take_mine, len(self.items))
        take_theirs = min(self.capacity - take_mine, len(other.items))
        self.items = random.sample(self.items, take_mine) + random.sample(other.items, take_theirs)
        self.seen = total

    @property
    def is_exact(self) -> bool:
        return self.seen == len(self.items)

    def median(self) -> float | None:
        if not self.items:
            return None
        return float(statistics.median(self.items))


# --------------------------------------------------------------------------- уникальные


@dataclass
class DistinctCounter:
    """Точное число уникальных значений, пока их не больше ``limit``, далее — HyperLogLog."""

    limit: int
    hashes: set[int] | None = field(default_factory=set)
    hll: HyperLogLog | None = None

    def add_hash(self, h: int) -> None:
        if self.hashes is not None:
            self.hashes.add(h)
            if len(self.hashes) > self.limit:
                self._promote()
        else:
            self.hll.add_hash(h)

    def _promote(self) -> None:
        self.hll = HyperLogLog()
        for h in self.hashes:
            self.hll.add_hash(h)
        self.hashes = None

    def merge(self, other: DistinctCounter) -> None:
        if self.hashes is not None and other.hashes is not None:
            self.hashes |= other.hashes
            if len(self.hashes) > self.limit:
                self._promote()
            return
        if self.hashes is not None:
            self._promote()
        if other.hashes is not None:
            for h in other.hashes:
                self.hll.add_hash(h)
        else:
            self.hll.merge(other.hll)

    @property
    def is_exact(self) -> bool:
        return self.hashes is not None

    def count(self) -> int:
        return len(self.hashes) if self.hashes is not None else self.hll.estimate()


# --------------------------------------------------------------------------- частоты


@dataclass
class TopValues:
    """Частоты значений с ограничением памяти.

    Когда различных значений становится больше ``2 * capacity``, остаются
    ``capacity`` самых частых. После такого «прореживания» частоты редких
    значений теряются, и результат помечается как приближённый.
    """

    capacity: int
    counts: Counter = field(default_factory=Counter)
    exact: bool = True

    def add(self, value: str) -> None:
        self.counts[value] += 1
        if len(self.counts) > 2 * self.capacity:
            self._prune()

    def merge(self, other: TopValues) -> None:
        self.counts.update(other.counts)
        self.exact = self.exact and other.exact
        if len(self.counts) > 2 * self.capacity:
            self._prune()

    def _prune(self) -> None:
        self.counts = Counter(dict(self.counts.most_common(self.capacity)))
        self.exact = False

    def most_common(self, n: int) -> list[tuple[str, int]]:
        return self.counts.most_common(n)


@dataclass
class LengthStats:
    """Распределение длин строк по интервалам степеней двойки: 1, 2–3, 4–7, 8–15, ..."""

    count: int = 0
    total: int = 0
    minimum: int | None = None
    maximum: int | None = None
    buckets: Counter = field(default_factory=Counter)

    def add(self, length: int) -> None:
        self.count += 1
        self.total += length
        if self.minimum is None or length < self.minimum:
            self.minimum = length
        if self.maximum is None or length > self.maximum:
            self.maximum = length
        self.buckets[length.bit_length() - 1] += 1

    def merge(self, other: LengthStats) -> None:
        if other.count == 0:
            return
        self.count += other.count
        self.total += other.total
        self.minimum = other.minimum if self.minimum is None else min(self.minimum, other.minimum)
        self.maximum = other.maximum if self.maximum is None else max(self.maximum, other.maximum)
        self.buckets.update(other.buckets)

    def histogram(self) -> list[dict[str, int]]:
        return [
            {"from": 1 << b, "to": (1 << (b + 1)) - 1, "count": self.buckets[b]}
            for b in sorted(self.buckets)
        ]

    @property
    def mean(self) -> float | None:
        return self.total / self.count if self.count else None


# --------------------------------------------------------------------------- столбец


@dataclass
class ColumnAccumulator:
    total: int
    nulls: int
    kinds: Counter
    numeric: NumericStats
    sample: Reservoir
    distinct: DistinctCounter
    top: TopValues
    lengths: LengthStats
    dt_min: datetime | None = None
    dt_max: datetime | None = None

    @classmethod
    def create(cls, params: ProfileParams) -> ColumnAccumulator:
        return cls(
            total=0,
            nulls=0,
            kinds=Counter(),
            numeric=NumericStats(),
            sample=Reservoir(params.median_sample_size),
            distinct=DistinctCounter(params.exact_distinct_limit),
            top=TopValues(params.top_values_capacity),
            lengths=LengthStats(),
        )

    def add(self, raw: str | None, null_markers: frozenset[str]) -> None:
        self.total += 1
        if raw is None:
            self.nulls += 1
            return
        value = raw.strip()
        if value.lower() in null_markers:
            self.nulls += 1
            return

        kind, number, moment = classify(value)
        self.kinds[kind] += 1
        if number is not None:
            self.numeric.add(number)
            self.sample.add(number)
        elif moment is not None:
            if self.dt_min is None or moment < self.dt_min:
                self.dt_min = moment
            if self.dt_max is None or moment > self.dt_max:
                self.dt_max = moment

        self.distinct.add_hash(hash64(value))
        self.top.add(value)
        self.lengths.add(len(value))

    def merge(self, other: ColumnAccumulator) -> None:
        self.total += other.total
        self.nulls += other.nulls
        self.kinds.update(other.kinds)
        self.numeric.merge(other.numeric)
        self.sample.merge(other.sample)
        self.distinct.merge(other.distinct)
        self.top.merge(other.top)
        self.lengths.merge(other.lengths)
        if other.dt_min is not None and (self.dt_min is None or other.dt_min < self.dt_min):
            self.dt_min = other.dt_min
        if other.dt_max is not None and (self.dt_max is None or other.dt_max > self.dt_max):
            self.dt_max = other.dt_max

    def finalize(self, *, threshold: float, top_limit: int) -> dict:
        """Превращает накопленное состояние в набор итоговых характеристик."""
        non_null = self.total - self.nulls
        inferred, confidence = decide_type(dict(self.kinds), non_null, threshold)
        distinct = self.distinct.count()

        # Ключ-кандидат: нет пропусков и все значения уникальны.
        # Для приближённого подсчёта допускаем погрешность HyperLogLog (≈ 3 сигмы).
        if self.distinct.is_exact:
            unique = distinct == self.total
        else:
            unique = distinct >= 0.975 * self.total
        is_key = (
            self.total > 0
            and self.nulls == 0
            and unique
            and inferred not in (Kind.FLOAT.value, Kind.BOOLEAN.value)
        )

        numeric = self.numeric
        has_numeric = numeric.count > 0
        return {
            "inferred_type": inferred,
            "type_confidence": round(confidence, 6),
            "type_counts": {str(k): v for k, v in sorted(self.kinds.items())},
            "total_count": self.total,
            "null_count": self.nulls,
            "null_ratio": (self.nulls / self.total) if self.total else 0.0,
            "distinct_count": distinct,
            "distinct_is_exact": self.distinct.is_exact,
            "is_key_candidate": is_key,
            "numeric_count": numeric.count,
            "numeric_min": numeric.minimum if has_numeric else None,
            "numeric_max": numeric.maximum if has_numeric else None,
            "numeric_mean": numeric.mean if has_numeric else None,
            "numeric_median": self.sample.median(),
            "numeric_stddev": numeric.stddev,
            "median_is_exact": self.sample.is_exact if has_numeric else None,
            "datetime_min": self.dt_min.isoformat() if self.dt_min else None,
            "datetime_max": self.dt_max.isoformat() if self.dt_max else None,
            "top_values": [{"value": v, "count": c} for v, c in self.top.most_common(top_limit)],
            "top_values_exact": self.top.exact,
            "length_min": self.lengths.minimum,
            "length_max": self.lengths.maximum,
            "length_mean": self.lengths.mean,
            "length_histogram": self.lengths.histogram(),
        }
