import time

from fastapi.testclient import TestClient

from heritage_agent.config import Settings
from heritage_agent.main import create_app
from heritage_agent.planner import DeterministicPlanner


def test_agent_api_and_capabilities(tmp_path, gateway):
    app = create_app(
        Settings(database_path=tmp_path / "api.db"),
        gateway=gateway,
        planner=DeterministicPlanner(),
    )
    with TestClient(app) as client:
        health = client.get("/actuator/health").json()
        assert health["status"] == "UP"
        assert health["plannerMode"] == "RULE_BASED_SUPERVISOR"
        capabilities = client.get("/v1/agent/capabilities").json()
        assert capabilities["durableCheckpoint"] is True
        assert capabilities["readOnlyTools"] is True

        response = client.post("/v1/agent/runs", json={"goal": "北京烤鸭怎么制作？"})
        assert response.status_code == 202
        run_id = response.json()["runId"]
        for _ in range(100):
            snapshot = client.get(f"/v1/agent/runs/{run_id}").json()
            if snapshot["status"] == "COMPLETED":
                break
            time.sleep(0.02)
        assert snapshot["status"] == "COMPLETED"
        assert snapshot["citations"][0]["foodName"] == "北京烤鸭"
        assert client.get("/v1/agent/runs").json()["items"][0]["runId"] == run_id
        assert client.get("/v1/agent/runs/not-found").status_code == 404
