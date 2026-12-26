from contextlib import asynccontextmanager
from typing import Any

from fastapi import FastAPI, HTTPException, Query, status
from fastapi.middleware.cors import CORSMiddleware

from . import __version__
from .agent import AgentRuntime
from .config import Settings, get_settings
from .domain import CreateRunRequest
from .gateway import JavaToolGateway
from .planner import FallbackPlanner, LlmPlanner


def create_app(
    settings: Settings | None = None,
    gateway: JavaToolGateway | None = None,
    planner: Any = None,
) -> FastAPI:
    settings = settings or get_settings()
    gateway = gateway or JavaToolGateway(settings.java_api_base, settings.tool_timeout_seconds)
    if planner is None:
        llm = (
            LlmPlanner(settings.llm_api_key, settings.llm_base_url, settings.llm_model)
            if settings.llm_api_key
            else None
        )
        planner = FallbackPlanner(llm)
    runtime = AgentRuntime(
        gateway=gateway,
        planner=planner,
        database_path=settings.database_path,
    )

    @asynccontextmanager
    async def lifespan(_: FastAPI):
        yield
        runtime.close()

    app = FastAPI(
        title="华韵味脉 · 非遗智研 Agent",
        version=__version__,
        description="可取消、可恢复、证据可审计的 LangGraph Agent 服务。",
        lifespan=lifespan,
    )
    app.state.runtime = runtime
    app.state.settings = settings
    app.add_middleware(
        CORSMiddleware,
        allow_origins=settings.cors_origin_list,
        allow_credentials=False,
        allow_methods=["GET", "POST", "OPTIONS"],
        allow_headers=["Content-Type", "Accept"],
    )

    @app.get("/actuator/health")
    def health() -> dict[str, Any]:
        return {
            "status": "UP",
            "service": "heritage-agent",
            "version": __version__,
            "plannerMode": settings.planner_label,
            "checkpoint": "SQLite",
        }

    @app.get("/v1/agent/capabilities")
    def capabilities() -> dict[str, Any]:
        return runtime.capabilities(settings.planner_label)

    @app.post("/v1/agent/runs", status_code=status.HTTP_202_ACCEPTED)
    def create_run(request: CreateRunRequest) -> dict[str, Any]:
        try:
            return runtime.create_run(request)
        except ValueError as exc:
            raise HTTPException(status_code=429, detail=str(exc)) from exc

    @app.get("/v1/agent/runs")
    def list_runs(limit: int = Query(default=20, ge=1, le=50)) -> dict[str, Any]:
        return {"items": runtime.list_runs(limit)}

    @app.get("/v1/agent/runs/{run_id}")
    def get_run(run_id: str) -> dict[str, Any]:
        try:
            return runtime.get_run(run_id)
        except KeyError as exc:
            raise HTTPException(status_code=404, detail="Agent run not found") from exc

    @app.post("/v1/agent/runs/{run_id}/cancel")
    def cancel_run(run_id: str) -> dict[str, Any]:
        try:
            return runtime.cancel_run(run_id)
        except KeyError as exc:
            raise HTTPException(status_code=404, detail="Agent run not found") from exc

    @app.post("/v1/agent/runs/{run_id}/resume")
    def resume_run(run_id: str) -> dict[str, Any]:
        try:
            return runtime.resume_run(run_id)
        except KeyError as exc:
            raise HTTPException(status_code=404, detail="Agent run not found") from exc
        except ValueError as exc:
            raise HTTPException(status_code=409, detail=str(exc)) from exc

    return app


app = create_app()
