from starlette.testclient import TestClient

from readdx.main import create_app


def test_swagger_ui_and_openapi_describe_the_real_api():
    client = TestClient(create_app())
    docs = client.get("/docs")
    assert docs.status_code == 200
    assert "swagger-ui-dist@3.24.3" in docs.text
    assert "/openapi.json" in docs.text

    schema = client.get("/openapi.json").json()
    assert schema["openapi"] == "3.0.2"
    assert {"get", "post"} <= set(schema["paths"]["/datasets"])
    assert "post" in schema["paths"]["/datasets/import"]
    assert "delete" in schema["paths"]["/datasets/{dataset_id}"]
    assert "/datasets/{dataset_id}/profile" in schema["paths"]
