import operator
from enum import StrEnum
from typing import Annotated, Any, TypedDict

from pydantic import BaseModel, Field, field_validator


class RunStatus(StrEnum):
    QUEUED = "QUEUED"
    RUNNING = "RUNNING"
    CANCELLING = "CANCELLING"
    CANCELLED = "CANCELLED"
    COMPLETED = "COMPLETED"
    COMPLETED_WITH_GAPS = "COMPLETED_WITH_GAPS"
    FAILED = "FAILED"


class RunContext(BaseModel):
    region: str = Field(default="", max_length=30)
    tastes: list[str] = Field(default_factory=list, max_length=8)
    favorite_food_ids: list[int] = Field(default_factory=list, max_length=20)
    limit: int = Field(default=5, ge=1, le=8)

    @field_validator("tastes")
    @classmethod
    def normalize_tastes(cls, values: list[str]) -> list[str]:
        return list(dict.fromkeys(value.strip()[:20] for value in values if value.strip()))


class CreateRunRequest(BaseModel):
    goal: str = Field(min_length=3, max_length=500)
    context: RunContext = Field(default_factory=RunContext)

    @field_validator("goal")
    @classmethod
    def normalize_goal(cls, value: str) -> str:
        normalized = " ".join(value.split())
        if len(normalized) < 3:
            raise ValueError("goal must contain at least 3 characters")
        return normalized


class PlanDecision(BaseModel):
    research_question: str = Field(min_length=3, max_length=300)
    include_recommendation: bool = False
    region: str = Field(default="", max_length=30)
    tastes: list[str] = Field(default_factory=list, max_length=8)
    limit: int = Field(default=5, ge=1, le=8)
    rationale: str = Field(default="", max_length=300)


class PlannerResult(BaseModel):
    decision: PlanDecision
    mode: str
    warning: str = ""


class AgentState(TypedDict, total=False):
    run_id: str
    goal: str
    context: dict[str, Any]
    status: str
    planner_mode: str
    planner_warning: str
    current_step: str
    plan: list[dict[str, Any]]
    decision: dict[str, Any]
    research: dict[str, Any]
    recommendation: dict[str, Any]
    verification: dict[str, Any]
    report: dict[str, Any]
    citations: list[dict[str, Any]]
    metrics: dict[str, Any]
    error: str
    created_at: str
    updated_at: str
    completed_at: str
    events: Annotated[list[dict[str, Any]], operator.add]
    traces: Annotated[list[dict[str, Any]], operator.add]


def utc_now() -> str:
    from datetime import UTC, datetime

    return datetime.now(UTC).isoformat()


def event(name: str, message: str, **payload: Any) -> dict[str, Any]:
    return {"name": name, "message": message, "timestamp": utc_now(), **payload}


def initial_state(run_id: str, request: CreateRunRequest) -> AgentState:
    now = utc_now()
    return {
        "run_id": run_id,
        "goal": request.goal,
        "context": request.context.model_dump(),
        "status": RunStatus.QUEUED.value,
        "planner_mode": "PENDING",
        "current_step": "queued",
        "plan": [],
        "citations": [],
        "created_at": now,
        "updated_at": now,
        "events": [],
        "traces": [],
    }
