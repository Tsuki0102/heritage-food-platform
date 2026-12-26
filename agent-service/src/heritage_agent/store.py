import json
import sqlite3
from contextlib import closing
from pathlib import Path
from typing import Any

from .domain import CreateRunRequest, RunStatus, utc_now


class RunStore:
    """Small durable run index; LangGraph checkpoints hold the full execution state."""

    def __init__(self, path: Path):
        self.path = path
        self.path.parent.mkdir(parents=True, exist_ok=True)
        with closing(self._connect()) as connection, connection:
            connection.execute(
                """
                CREATE TABLE IF NOT EXISTS agent_runs (
                    run_id TEXT PRIMARY KEY,
                    goal TEXT NOT NULL,
                    request_json TEXT NOT NULL,
                    status TEXT NOT NULL,
                    current_step TEXT NOT NULL,
                    error TEXT NOT NULL DEFAULT '',
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                )
                """
            )
            connection.execute(
                "CREATE INDEX IF NOT EXISTS idx_agent_runs_created ON agent_runs(created_at DESC)"
            )

    def _connect(self) -> sqlite3.Connection:
        connection = sqlite3.connect(self.path, timeout=15)
        connection.row_factory = sqlite3.Row
        return connection

    def create(self, run_id: str, request: CreateRunRequest) -> None:
        now = utc_now()
        with closing(self._connect()) as connection, connection:
            connection.execute(
                """
                INSERT INTO agent_runs(
                    run_id, goal, request_json, status, current_step, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    run_id,
                    request.goal,
                    request.model_dump_json(),
                    RunStatus.QUEUED.value,
                    "queued",
                    now,
                    now,
                ),
            )

    def request(self, run_id: str) -> CreateRunRequest:
        row = self.get(run_id)
        return CreateRunRequest.model_validate_json(row["request_json"])

    def update(
        self,
        run_id: str,
        *,
        status: RunStatus | str | None = None,
        current_step: str | None = None,
        error: str | None = None,
    ) -> None:
        assignments = ["updated_at = ?"]
        values: list[Any] = [utc_now()]
        if status is not None:
            assignments.append("status = ?")
            values.append(status.value if isinstance(status, RunStatus) else status)
        if current_step is not None:
            assignments.append("current_step = ?")
            values.append(current_step)
        if error is not None:
            assignments.append("error = ?")
            values.append(error)
        values.append(run_id)
        with closing(self._connect()) as connection, connection:
            connection.execute(
                f"UPDATE agent_runs SET {', '.join(assignments)} WHERE run_id = ?",
                values,
            )

    def get(self, run_id: str) -> dict[str, Any]:
        with closing(self._connect()) as connection, connection:
            row = connection.execute(
                "SELECT * FROM agent_runs WHERE run_id = ?", (run_id,)
            ).fetchone()
        if row is None:
            raise KeyError(run_id)
        return dict(row)

    def list(self, limit: int = 20) -> list[dict[str, Any]]:
        with closing(self._connect()) as connection, connection:
            rows = connection.execute(
                "SELECT * FROM agent_runs ORDER BY created_at DESC LIMIT ?", (limit,)
            ).fetchall()
        return [dict(row) for row in rows]

    def mark_interrupted(self) -> int:
        with closing(self._connect()) as connection, connection:
            cursor = connection.execute(
                """
                UPDATE agent_runs
                SET status = ?, current_step = 'interrupted', error = ?, updated_at = ?
                WHERE status IN (?, ?, ?)
                """,
                (
                    RunStatus.FAILED.value,
                    "Agent 服务曾中断，可从最近检查点恢复。",
                    utc_now(),
                    RunStatus.RUNNING.value,
                    RunStatus.QUEUED.value,
                    RunStatus.CANCELLING.value,
                ),
            )
        return cursor.rowcount

    def export_request(self, run_id: str) -> dict[str, Any]:
        return json.loads(self.get(run_id)["request_json"])
