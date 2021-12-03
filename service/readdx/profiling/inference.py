"""Классификация отдельных значений по типам.

Порядок проверок важен: логическое значение проверяется раньше целого,
поэтому «1» и «0» считаются целыми, а «true»/«да» — логическими.
Числа с ведущим нулём («007», «0123») считаются строками: обычно это коды,
а не количества, и превращение их в число теряет информацию.
"""

from __future__ import annotations

import re
from datetime import datetime, timezone
from enum import Enum


class Kind(str, Enum):
    BOOLEAN = "boolean"
    INTEGER = "integer"
    FLOAT = "float"
    DATETIME = "datetime"
    STRING = "string"


# Итоговый тип столбца, в котором нет ни одного непустого значения
UNKNOWN = "unknown"

BOOLEAN_VALUES = frozenset({"true", "false", "yes", "no", "t", "f", "y", "n", "да", "нет"})

_INT_RE = re.compile(r"[+-]?(?:0|[1-9]\d*)")
# Требуем точку или экспоненту: числа без них уже отсеяны как целые или строки
_FLOAT_RE = re.compile(r"[+-]?(?:(?:\d+\.\d*|\.\d+)(?:[eE][+-]?\d+)?|\d+[eE][+-]?\d+)")
# Десятичная запятая, характерная для русскоязычных выгрузок: «10,5»
_DECIMAL_COMMA_RE = re.compile(r"[+-]?\d+,\d+")

_ISO_RE = re.compile(
    r"\d{4}-\d{2}-\d{2}"
    r"(?:[T ]\d{2}:\d{2}(?::\d{2}(?:[.,]\d{1,6})?)?(?:Z|[+-]\d{2}(?::?\d{2})?)?)?"
)
_TIME_PART = r"(?:[ T](\d{1,2}):(\d{2})(?::(\d{2}))?)?"
_DMY_DOT_RE = re.compile(r"(\d{1,2})\.(\d{1,2})\.(\d{4})" + _TIME_PART)
_SLASH_RE = re.compile(r"(\d{1,2})/(\d{1,2})/(\d{4})" + _TIME_PART)
_YMD_SLASH_RE = re.compile(r"(\d{4})/(\d{1,2})/(\d{1,2})" + _TIME_PART)


def parse_datetime(value: str) -> datetime | None:
    """Пытается распознать дату/время. Возвращает «наивное» значение в UTC или None."""
    if not value or not value[0].isdigit():
        return None

    if _ISO_RE.fullmatch(value):
        try:
            normalized = value.replace(",", ".")
            if normalized.endswith("Z"):
                normalized = normalized[:-1] + "+00:00"
            parsed = datetime.fromisoformat(normalized)
        except ValueError:
            return None
        return _to_naive_utc(parsed)

    match = _DMY_DOT_RE.fullmatch(value)
    if match:
        day, month, year = match.group(1, 2, 3)
        return _build(year, month, day, match.group(4, 5, 6))

    match = _YMD_SLASH_RE.fullmatch(value)
    if match:
        year, month, day = match.group(1, 2, 3)
        return _build(year, month, day, match.group(4, 5, 6))

    match = _SLASH_RE.fullmatch(value)
    if match:
        first, second, year = match.group(1, 2, 3)
        # Неоднозначный формат: если первое число больше 12 — это день (dd/mm/yyyy),
        # иначе предполагаем американский порядок mm/dd/yyyy
        if int(first) > 12:
            return _build(year, second, first, match.group(4, 5, 6))
        return _build(year, first, second, match.group(4, 5, 6))

    return None


def _build(year: str, month: str, day: str, time_parts: tuple[str | None, ...]) -> datetime | None:
    hour, minute, second = time_parts
    try:
        return datetime(
            int(year),
            int(month),
            int(day),
            int(hour or 0),
            int(minute or 0),
            int(second or 0),
        )
    except ValueError:
        return None


def _to_naive_utc(value: datetime) -> datetime:
    if value.tzinfo is None:
        return value
    return value.astimezone(timezone.utc).replace(tzinfo=None)


def classify(value: str) -> tuple[Kind, float | None, datetime | None]:
    """Определяет тип одного непустого значения.

    Возвращает тип и, если применимо, числовое значение или дату.
    Значение должно быть уже очищено от пробелов по краям.
    """
    if len(value) <= 5 and value.lower() in BOOLEAN_VALUES:
        return Kind.BOOLEAN, None, None

    first = value[0]
    if first.isdigit() or first in "+-.":
        if _INT_RE.fullmatch(value):
            return Kind.INTEGER, float(int(value)), None
        if _FLOAT_RE.fullmatch(value):
            number = float(value)
            if number != number or number in (float("inf"), float("-inf")):
                return Kind.STRING, None, None
            return Kind.FLOAT, number, None
        if _DECIMAL_COMMA_RE.fullmatch(value):
            return Kind.FLOAT, float(value.replace(",", ".")), None
        moment = parse_datetime(value)
        if moment is not None:
            return Kind.DATETIME, None, moment

    return Kind.STRING, None, None


def decide_type(counts: dict[str, int], non_null: int, threshold: float) -> tuple[str, float]:
    """Выбирает итоговый тип столбца по счётчикам типов значений.

    Берётся наиболее специфичный тип, которому соответствует не менее
    ``threshold`` непустых значений. Целые считаются частным случаем вещественных.
    Возвращает тип и долю значений, которые ему соответствуют.
    """
    if non_null == 0:
        return UNKNOWN, 0.0

    booleans = counts.get(Kind.BOOLEAN, 0)
    integers = counts.get(Kind.INTEGER, 0)
    floats = counts.get(Kind.FLOAT, 0)
    datetimes = counts.get(Kind.DATETIME, 0)

    if booleans / non_null >= threshold:
        return Kind.BOOLEAN.value, booleans / non_null
    # Хотя бы одно дробное значение делает числовой столбец вещественным:
    # иначе дробная часть потерялась бы при интерпретации
    if floats == 0 and integers / non_null >= threshold:
        return Kind.INTEGER.value, integers / non_null
    if (integers + floats) / non_null >= threshold:
        return Kind.FLOAT.value, (integers + floats) / non_null
    if datetimes / non_null >= threshold:
        return Kind.DATETIME.value, datetimes / non_null
    # Строкой можно представить любое значение
    return Kind.STRING.value, 1.0
