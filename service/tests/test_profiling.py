import random
from datetime import datetime

import pytest

from readdx.config import DEFAULT_NULL_MARKERS
from readdx.profiling.accumulators import ColumnAccumulator, ProfileParams, Reservoir
from readdx.profiling.chunk import profile_chunk
from readdx.profiling.hll import HyperLogLog, hash64
from readdx.profiling.inference import Kind, classify, decide_type, parse_datetime

PARAMS = ProfileParams(null_markers=frozenset(DEFAULT_NULL_MARKERS), exact_distinct_limit=1000)


@pytest.mark.parametrize(
    ("value", "kind"),
    [
        ("42", Kind.INTEGER),
        ("-7", Kind.INTEGER),
        ("0", Kind.INTEGER),
        ("007", Kind.STRING),
        ("3.14", Kind.FLOAT),
        ("1e5", Kind.FLOAT),
        ("10,5", Kind.FLOAT),
        ("true", Kind.BOOLEAN),
        ("Да", Kind.BOOLEAN),
        ("2019-03-01", Kind.DATETIME),
        ("2019-03-01T10:20:30Z", Kind.DATETIME),
        ("01.03.2019 10:20", Kind.DATETIME),
        ("31/12/2018", Kind.DATETIME),
        ("2019-02-30", Kind.STRING),
        ("hello", Kind.STRING),
    ],
)
def test_classify(value, kind):
    assert classify(value)[0] == kind


def test_parse_datetime_normalizes_timezone():
    assert parse_datetime("2019-03-01T12:00:00+03:00") == datetime(2019, 3, 1, 9, 0, 0)


def test_decide_type_prefers_most_specific():
    assert decide_type({"integer": 99, "float": 1}, 100, 0.95) == ("float", 1.0)
    assert decide_type({"integer": 100}, 100, 0.95) == ("integer", 1.0)
    assert decide_type({"integer": 50, "string": 50}, 100, 0.95) == ("string", 1.0)
    assert decide_type({}, 0, 0.95) == ("unknown", 0.0)


def test_hyperloglog_accuracy():
    hll = HyperLogLog()
    n = 200_000
    for i in range(n):
        hll.add_hash(hash64(f"value-{i}"))
    assert abs(hll.estimate() - n) / n < 0.03


def test_reservoir_merge_keeps_capacity():
    a, b = Reservoir(100), Reservoir(100)
    for i in range(1000):
        a.add(float(i))
        b.add(float(i + 1000))
    a.merge(b)
    assert a.seen == 2000
    assert len(a.items) == 100
    assert not a.is_exact


def _feed(values, params=PARAMS):
    acc = ColumnAccumulator.create(params)
    for v in values:
        acc.add(v, params.null_markers)
    return acc


def test_merge_equals_single_pass():
    rng = random.Random(1)
    values = [str(rng.randint(-50, 50)) if rng.random() > 0.1 else "" for _ in range(3000)]
    whole = _feed(values).finalize(threshold=0.95, top_limit=5)

    left, right = _feed(values[:1234]), _feed(values[1234:])
    left.merge(right)
    merged = left.finalize(threshold=0.95, top_limit=5)

    for key in ("inferred_type", "total_count", "null_count", "distinct_count", "numeric_min", "numeric_max"):
        assert merged[key] == whole[key], key
    assert merged["numeric_mean"] == pytest.approx(whole["numeric_mean"])
    assert merged["numeric_stddev"] == pytest.approx(whole["numeric_stddev"])
    assert merged["numeric_median"] == whole["numeric_median"]  # выборка ещё точная
    assert merged["top_values"] == whole["top_values"]


def test_distinct_switches_to_hll_and_key_detection():
    values = [str(i) for i in range(5000)]
    result = _feed(values).finalize(threshold=0.95, top_limit=3)
    assert result["distinct_is_exact"] is False
    assert abs(result["distinct_count"] - 5000) < 250
    assert result["is_key_candidate"] is True

    small = _feed(["a", "b", "a"]).finalize(threshold=0.95, top_limit=3)
    assert small["distinct_is_exact"] is True
    assert small["distinct_count"] == 2
    assert small["is_key_candidate"] is False
    assert small["top_values"][0] == {"value": "a", "count": 2}


def test_profile_chunk_handles_irregular_rows(tmp_path):
    chunk = tmp_path / "chunk.csv"
    chunk.write_text('id,name,score\n1,"Иван, мл.",10.5\n2,Анна\n3,Пётр,7,лишнее\n', encoding="utf-8")
    profile = profile_chunk(str(chunk), 3, True, PARAMS)
    assert profile.rows == 3
    name, score = profile.columns[1], profile.columns[2]
    assert name.top.counts["Иван, мл."] == 1
    assert score.nulls == 1
    assert score.numeric.count == 2
