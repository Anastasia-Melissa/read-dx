"""Сквозные тесты API. Сегментация выполняется настоящим модулем на Java.

По умолчанию используется SQLite; чтобы прогнать на PostgreSQL, задайте
READDX_TEST_DATABASE_URL=postgresql+psycopg2://...
"""

import os
import shutil
import time
from concurrent.futures import ThreadPoolExecutor

import pytest
from starlette.testclient import TestClient

from readdx.config import Settings
from readdx.main import create_app
from readdx.pipeline.runner import JobRunner

JAR = Settings().splitter_jar

pytestmark = pytest.mark.skipif(
    not JAR.is_file() or shutil.which("java") is None,
    reason="нужны java и собранный splitter/target/read-dx-splitter.jar",
)


@pytest.fixture
def client(tmp_path):
    settings = Settings(
        database_url=os.environ.get("READDX_TEST_DATABASE_URL", f"sqlite:///{tmp_path / 'test.db'}"),
        storage_dir=tmp_path / "storage",
        import_dir=tmp_path / "import",
        max_concurrent_jobs=1,
    )
    (tmp_path / "import").mkdir()

    def runner_factory(s, factory):
        # В тестах профилируем в потоках, чтобы не запускать отдельные процессы
        return JobRunner(s, factory, profile_executor=ThreadPoolExecutor(2))

    app = create_app(settings, runner_factory=runner_factory)
    with TestClient(app) as test_client:
        test_client.import_dir = tmp_path / "import"
        yield test_client


def _wait(client, dataset_id, timeout=60):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        body = client.get(f"/datasets/{dataset_id}").json()
        if body["status"] in ("completed", "failed"):
            return body
        time.sleep(0.2)
    raise AssertionError("обработка не завершилась вовремя")


def _sample_csv() -> bytes:
    lines = ["код;имя;сумма;дата;активен"]
    for i in range(1, 501):
        amount = "" if i % 50 == 0 else f"{i * 1.5:.2f}".replace(".", ",")
        lines.append(f"{i};Клиент {i % 7};{amount};{(i % 28) + 1:02d}.03.2019;{'да' if i % 2 else 'нет'}")
    return ("\n".join(lines) + "\n").encode("cp1251")


def test_upload_and_profile(client):
    response = client.post(
        "/datasets",
        files={"file": ("clients.csv", _sample_csv(), "text/csv")},
        data={"chunk_size_mb": "1"},
    )
    assert response.status_code == 202, response.text
    dataset_id = response.json()["id"]

    body = _wait(client, dataset_id)
    assert body["status"] == "completed", body["error"]
    assert body["dialect"]["encoding"] == "windows-1251"
    assert body["dialect"]["delimiter"] == ";"
    assert body["dialect"]["has_header"] is True
    assert body["row_count"] == 500
    assert body["column_count"] == 5

    profile = client.get(f"/datasets/{dataset_id}/profile").json()
    columns = {c["name"]: c for c in profile["columns"]}
    assert profile["key_candidates"] == ["код"]

    assert columns["код"]["inferred_type"] == "integer"
    assert columns["код"]["numeric"]["min"] == 1
    assert columns["код"]["numeric"]["max"] == 500

    assert columns["сумма"]["inferred_type"] == "float"
    assert columns["сумма"]["missing"]["count"] == 10

    assert columns["дата"]["inferred_type"] == "datetime"
    assert columns["дата"]["datetime"]["min"].startswith("2019-03-01")

    assert columns["активен"]["inferred_type"] == "boolean"
    assert columns["имя"]["inferred_type"] == "string"
    assert columns["имя"]["distinct"] == {"count": 7, "exact": True}
    assert len(columns["имя"]["categorical"]["top_values"]) == 7

    chunks = client.get(f"/datasets/{dataset_id}/chunks").json()
    assert sum(c["row_count"] for c in chunks) == 500
    download = client.get(f"/datasets/{dataset_id}/chunks/0/download")
    assert download.status_code == 200
    assert download.text.startswith("код,имя,сумма,дата,активен\n")

    assert client.delete(f"/datasets/{dataset_id}").status_code == 204
    assert client.get(f"/datasets/{dataset_id}").status_code == 404


def test_import_rejects_path_traversal(client):
    response = client.post("/datasets/import", json={"path": "../../etc/passwd"})
    assert response.status_code == 403


def test_import_with_overrides(client):
    (client.import_dir / "data.tsv").write_text("1\t2\n3\t4\n", encoding="utf-8")
    response = client.post("/datasets/import", json={"path": "data.tsv", "delimiter": "tab", "has_header": False})
    assert response.status_code == 202, response.text
    body = _wait(client, response.json()["id"])
    assert body["status"] == "completed", body["error"]
    assert body["dialect"]["delimiter"] == "\t"
    assert body["row_count"] == 2
    profile = client.get(f"/datasets/{body['id']}/profile").json()
    assert [c["name"] for c in profile["columns"]] == ["column_1", "column_2"]


def test_failed_split_is_reported(client):
    response = client.post(
        "/datasets",
        files={"file": ("x.csv", b"a,b\n1,2\n", "text/csv")},
        data={"encoding": "no-such-charset"},
    )
    body = _wait(client, response.json()["id"])
    assert body["status"] == "failed"
    assert "no-such-charset" in body["error"]
    assert client.get(f"/datasets/{body['id']}/profile").status_code == 409
