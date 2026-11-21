from fastapi.testclient import TestClient

from flipperino.main import app


def test_healthz_reports_service_identity() -> None:
    with TestClient(app) as client:
        response = client.get("/healthz")

    assert response.status_code == 200
    assert response.json() == {
        "status": "ok",
        "service": "flipperino-api",
        "version": "0.9.0",
    }
