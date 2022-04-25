"""HyperLogLog — приближённый подсчёт числа уникальных значений.

Используется, когда точное множество хешей становится слишком большим.
При p = 14 (16384 регистра, 16 КБ памяти) стандартная относительная ошибка ≈ 0,8 %.
"""

from __future__ import annotations

import hashlib
import math

_MASK_64 = (1 << 64) - 1


def hash64(value: str) -> int:
    """Стабильный 64-битный хеш строки.

    Встроенный hash() не подходит: он рандомизирован для каждого процесса,
    а накопители из разных процессов нужно сливать.
    """
    digest = hashlib.blake2b(value.encode("utf-8", "surrogatepass"), digest_size=8).digest()
    return int.from_bytes(digest, "big")


class HyperLogLog:
    __slots__ = ("p", "m", "registers")

    def __init__(self, p: int = 14) -> None:
        if not 4 <= p <= 18:
            raise ValueError("p должно быть в диапазоне 4..18")
        self.p = p
        self.m = 1 << p
        self.registers = bytearray(self.m)

    def add_hash(self, h: int) -> None:
        index = h >> (64 - self.p)
        rest = (h << self.p) & _MASK_64
        # Позиция первой единицы в оставшихся (64 - p) битах, считая с 1
        rank = (64 - self.p + 1) if rest == 0 else (64 - rest.bit_length() + 1)
        if rank > self.registers[index]:
            self.registers[index] = rank

    def merge(self, other: HyperLogLog) -> None:
        if other.p != self.p:
            raise ValueError("Нельзя сливать HyperLogLog с разной точностью")
        mine = self.registers
        theirs = other.registers
        for i in range(self.m):
            if theirs[i] > mine[i]:
                mine[i] = theirs[i]

    def estimate(self) -> int:
        m = self.m
        alpha = 0.7213 / (1 + 1.079 / m)
        total = 0.0
        zeros = 0
        for r in self.registers:
            total += 2.0 ** -r
            if r == 0:
                zeros += 1
        raw = alpha * m * m / total
        # Поправка для малых значений: линейный подсчёт по пустым регистрам
        if raw <= 2.5 * m and zeros:
            return round(m * math.log(m / zeros))
        return round(raw)
