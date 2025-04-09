"""Проверка ограничения загрузок без запуска Java и фоновых заданий."""

import pytest
from starlette.testclient import TestClient
from pydantic import ValidationError

from readdx.config import Settings
from readdx.main import create_app


class RecordingRunner:
    def __init__(self, settings, session_factory):
        self.submitted = []

    def recover_interrupted(self):
        return 0

    def submit(self, dataset_id):
        self.submitted.append(dataset_id)

    def shutdown(self):
        pass


@pytest.fixture
def make_client(tmp_path, monkeypatch):
    # Маленький буфер проверяет очистку после частичной записи.
    monkeypatch.setattr("readdx.api.datasets._COPY_BUFFER", 4)

    def create(limit):
        settings = Settings(
            database_url=f"sqlite:///{tmp_path / 'test.db'}",
            storage_dir=tmp_path / "storage",
            max_upload_bytes=limit,
        )
        return TestClient(create_app(settings, runner_factory=RecordingRunner))

    return create


def test_upload_at_limit_is_accepted(make_client):
    with make_client(10) as client:
        response = client.post("/datasets", files={"file": ("data.csv", b"0123456789", "text/csv")})
        assert response.status_code == 202
        assert response.json()["size_bytes"] == 10
        assert len(client.app.state.runner.submitted) == 1
        source = next((client.app.state.settings.storage_dir / "datasets").glob("*/source.csv"))
        assert source.read_bytes() == b"0123456789"


def test_upload_over_limit_cleans_up_and_does_not_create_job(make_client):
    with make_client(10) as client:
        response = client.post("/datasets", files={"file": ("data.csv", b"01234567890", "text/csv")})
        assert response.status_code == 413
        assert client.get("/datasets").json()["total"] == 0
        assert client.app.state.runner.submitted == []
        assert list((client.app.state.settings.storage_dir / "datasets").iterdir()) == []


def test_upload_without_limit_and_empty_file(make_client):
    with make_client(None) as client:
        response = client.post("/datasets", files={"file": ("data.csv", b"01234567890", "text/csv")})
        assert response.status_code == 202
        empty = client.post("/datasets", files={"file": ("empty.csv", b"", "text/csv")})
        assert empty.status_code == 422
        assert client.get("/datasets").json()["total"] == 1
        assert len(client.app.state.runner.submitted) == 1


def test_limit_is_configurable_and_must_be_positive(monkeypatch):
    monkeypatch.setenv("READDX_MAX_UPLOAD_BYTES", "10")
    assert Settings().max_upload_bytes == 10
    monkeypatch.setenv("READDX_MAX_UPLOAD_BYTES", "0")
    with pytest.raises(ValidationError):
        Settings()
