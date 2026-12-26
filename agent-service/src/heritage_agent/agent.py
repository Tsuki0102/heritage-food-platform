import sqlite3
import threading
import time
import uuid
from pathlib import Path
from typing import Any

from langgraph.checkpoint.sqlite import SqliteSaver
from langgraph.graph import END, START, StateGraph

from .domain import (
    AgentState,
    CreateRunRequest,
    RunContext,
    RunStatus,
    event,
    initial_state,
    utc_now,
)
from .gateway import JavaToolGateway, ToolGatewayError
from .planner import Planner
from .store import RunStore


class RunCancelled(RuntimeError):
    pass


class AgentRuntime:
    def __init__(
        self,
        *,
        gateway: JavaToolGateway,
        planner: Planner,
        database_path: Path,
    ):
        self.gateway = gateway
        self.planner = planner
        self.store = RunStore(database_path)
        self.store.mark_interrupted()
        self._cancel_events: dict[str, threading.Event] = {}
        self._threads: dict[str, threading.Thread] = {}
        self._checkpoint_connection = sqlite3.connect(
            database_path,
            check_same_thread=False,
            timeout=15,
        )
        self.checkpointer = SqliteSaver(self._checkpoint_connection)
        self.checkpointer.setup()
        self.graph = self._build_graph()

    def _build_graph(self):
        builder = StateGraph(AgentState)
        builder.add_node("supervise", self._supervise)
        builder.add_node("research", self._research)
        builder.add_node("recommend", self._recommend)
        builder.add_node("verify", self._verify)
        builder.add_node("report", self._report)
        builder.add_edge(START, "supervise")
        builder.add_edge("supervise", "research")
        builder.add_conditional_edges(
            "research",
            lambda state: "recommend" if state["decision"]["include_recommendation"] else "verify",
            {"recommend": "recommend", "verify": "verify"},
        )
        builder.add_edge("recommend", "verify")
        builder.add_edge("verify", "report")
        builder.add_edge("report", END)
        return builder.compile(checkpointer=self.checkpointer)

    @staticmethod
    def _plan_with_status(
        plan: list[dict[str, Any]], step_id: str, status: str
    ) -> list[dict[str, Any]]:
        return [{**step, "status": status if step["id"] == step_id else step["status"]} for step in plan]

    def _ensure_active(self, state: AgentState) -> None:
        run_id = state["run_id"]
        cancel_event = self._cancel_events.setdefault(run_id, threading.Event())
        if cancel_event.is_set():
            raise RunCancelled(run_id)

    def _supervise(self, state: AgentState) -> AgentState:
        self._ensure_active(state)
        run_id = state["run_id"]
        self.store.update(run_id, current_step="supervise")
        context = RunContext.model_validate(state["context"])
        result = self.planner.plan(state["goal"], context)
        decision = result.decision
        plan = [
            {
                "id": "research",
                "title": "非遗证据检索",
                "tool": "search_heritage_knowledge",
                "status": "pending",
            }
        ]
        if decision.include_recommendation:
            plan.append(
                {
                    "id": "recommend",
                    "title": "可解释偏好匹配",
                    "tool": "recommend_heritage_food",
                    "status": "pending",
                }
            )
        plan.extend(
            [
                {"id": "verify", "title": "证据与执行审校", "tool": None, "status": "pending"},
                {"id": "report", "title": "生成可审计报告", "tool": None, "status": "pending"},
            ]
        )
        events = [
            event(
                "plan_created",
                f"已生成 {len(plan)} 步执行计划",
                plannerMode=result.mode,
                rationale=decision.rationale,
            )
        ]
        if result.warning:
            events.append(event("planner_fallback", result.warning, level="warning"))
        return {
            "status": RunStatus.RUNNING.value,
            "planner_mode": result.mode,
            "planner_warning": result.warning,
            "decision": decision.model_dump(),
            "plan": plan,
            "current_step": "research",
            "updated_at": utc_now(),
            "events": events,
        }

    def _research(self, state: AgentState) -> AgentState:
        self._ensure_active(state)
        run_id = state["run_id"]
        self.store.update(run_id, current_step="research")
        question = state["decision"]["research_question"]
        started = time.perf_counter()
        plan = self._plan_with_status(state["plan"], "research", "running")
        try:
            research = self.gateway.search_knowledge(question)
            sources = research.get("sources", [])
            citations = [
                {
                    "sourceId": source.get("sourceId", ""),
                    "foodId": source.get("foodId"),
                    "foodName": source.get("foodName", ""),
                    "section": source.get("section", ""),
                    "snippet": source.get("snippet", ""),
                    "url": source.get("url", ""),
                    "relevance": source.get("relevance", 0),
                }
                for source in sources
                if isinstance(source, dict)
            ]
            trace = {
                "stepId": "research",
                "tool": "search_heritage_knowledge",
                "input": {"question": question},
                "output": research,
                "status": "success",
                "latencyMs": round((time.perf_counter() - started) * 1000, 1),
                "timestamp": utc_now(),
            }
            return {
                "research": research,
                "citations": citations,
                "plan": self._plan_with_status(plan, "research", "completed"),
                "current_step": "recommend" if state["decision"]["include_recommendation"] else "verify",
                "traces": [trace],
                "events": [event("tool_completed", f"知识检索返回 {len(citations)} 条来源", stepId="research")],
            }
        except ToolGatewayError as exc:
            trace = {
                "stepId": "research",
                "tool": "search_heritage_knowledge",
                "input": {"question": question},
                "output": {},
                "status": "error",
                "error": str(exc),
                "latencyMs": round((time.perf_counter() - started) * 1000, 1),
                "timestamp": utc_now(),
            }
            return {
                "research": {"error": str(exc), "sources": []},
                "citations": [],
                "plan": self._plan_with_status(plan, "research", "error"),
                "current_step": "recommend" if state["decision"]["include_recommendation"] else "verify",
                "traces": [trace],
                "events": [event("tool_failed", str(exc), stepId="research", level="error")],
            }

    def _recommend(self, state: AgentState) -> AgentState:
        self._ensure_active(state)
        run_id = state["run_id"]
        self.store.update(run_id, current_step="recommend")
        decision = state["decision"]
        original_context = state["context"]
        payload = {
            "region": decision.get("region", ""),
            "tastes": decision.get("tastes", []),
            "favorite_food_ids": original_context.get("favorite_food_ids", []),
            "limit": decision.get("limit", 5),
        }
        started = time.perf_counter()
        plan = self._plan_with_status(state["plan"], "recommend", "running")
        try:
            recommendation = self.gateway.recommend(**payload)
            items = recommendation.get("items", [])
            trace = {
                "stepId": "recommend",
                "tool": "recommend_heritage_food",
                "input": {
                    "region": payload["region"],
                    "tastes": payload["tastes"],
                    "favoriteFoodIds": payload["favorite_food_ids"],
                    "limit": payload["limit"],
                },
                "output": recommendation,
                "status": "success",
                "latencyMs": round((time.perf_counter() - started) * 1000, 1),
                "timestamp": utc_now(),
            }
            return {
                "recommendation": recommendation,
                "plan": self._plan_with_status(plan, "recommend", "completed"),
                "current_step": "verify",
                "traces": [trace],
                "events": [event("tool_completed", f"推荐引擎返回 {len(items)} 项结果", stepId="recommend")],
            }
        except ToolGatewayError as exc:
            trace = {
                "stepId": "recommend",
                "tool": "recommend_heritage_food",
                "input": payload,
                "output": {},
                "status": "error",
                "error": str(exc),
                "latencyMs": round((time.perf_counter() - started) * 1000, 1),
                "timestamp": utc_now(),
            }
            return {
                "recommendation": {"error": str(exc), "items": []},
                "plan": self._plan_with_status(plan, "recommend", "error"),
                "current_step": "verify",
                "traces": [trace],
                "events": [event("tool_failed", str(exc), stepId="recommend", level="error")],
            }

    def _verify(self, state: AgentState) -> AgentState:
        self._ensure_active(state)
        self.store.update(state["run_id"], current_step="verify")
        traces = state.get("traces", [])
        successful = sum(trace["status"] == "success" for trace in traces)
        citation_count = len(state.get("citations", []))
        recommendation_count = len(state.get("recommendation", {}).get("items", []))
        expected_evidence = 1 + int(state["decision"]["include_recommendation"])
        covered_evidence = int(citation_count > 0) + int(
            state["decision"]["include_recommendation"] and recommendation_count > 0
        )
        evidence_coverage = covered_evidence / expected_evidence if expected_evidence else 0
        tool_success_rate = successful / len(traces) if traces else 0
        limitations: list[str] = []
        if citation_count == 0:
            limitations.append("知识检索未获得可引用来源，相关事实部分不能作为已证实结论。")
        if state["decision"]["include_recommendation"] and recommendation_count == 0:
            limitations.append("偏好条件过窄或推荐工具未返回结果。")
        if successful < len(traces):
            limitations.append("至少一个工具调用失败，请检查 Java 服务或稍后恢复任务。")
        verification = {
            "grounded": covered_evidence > 0,
            "limitations": limitations,
            "policy": "DETERMINISTIC_EVIDENCE_CHECK",
        }
        metrics = {
            "toolSuccessRate": round(tool_success_rate, 4),
            "evidenceCoverage": round(evidence_coverage, 4),
            "citationCount": citation_count,
            "recommendationCount": recommendation_count,
            "toolCallCount": len(traces),
        }
        return {
            "verification": verification,
            "metrics": metrics,
            "plan": self._plan_with_status(state["plan"], "verify", "completed"),
            "current_step": "report",
            "events": [
                event(
                    "verification_completed",
                    f"证据覆盖率 {evidence_coverage:.0%}，工具成功率 {tool_success_rate:.0%}",
                )
            ],
        }

    def _report(self, state: AgentState) -> AgentState:
        self._ensure_active(state)
        research = state.get("research", {})
        recommendation = state.get("recommendation", {})
        verification = state.get("verification", {})
        sections: list[str] = []
        if research.get("answer"):
            sections.append(research["answer"])
        items = recommendation.get("items", [])
        if items:
            recommendation_lines = []
            for index, item in enumerate(items, start=1):
                reasons = "；".join(item.get("reasons", [])[:3])
                recommendation_lines.append(f"{index}. {item.get('name', '未命名')}：{reasons}")
            sections.append("偏好匹配结果：\n" + "\n".join(recommendation_lines))
        if not sections:
            sections.append("本次执行未获得足够的站内证据，无法形成可靠结论。请调整目标或检查服务状态。")
        has_gaps = bool(verification.get("limitations")) or not verification.get("grounded", False)
        status = RunStatus.COMPLETED_WITH_GAPS if has_gaps else RunStatus.COMPLETED
        report = {
            "title": "非遗智研执行报告",
            "summary": "\n\n".join(sections),
            "plannerRationale": state["decision"].get("rationale", ""),
            "generationMode": "EVIDENCE_ASSEMBLED_REPORT",
            "retrievalMode": research.get("retrievalMode", ""),
            "knowledgeGenerationMode": research.get("generationMode", ""),
            "recommendationStrategy": recommendation.get("strategy", ""),
            "limitations": verification.get("limitations", []),
            "citationPolicy": "仅展示工具实际返回的来源，不补充未验证引用。",
        }
        return {
            "status": status.value,
            "report": report,
            "plan": self._plan_with_status(state["plan"], "report", "completed"),
            "current_step": "completed",
            "updated_at": utc_now(),
            "completed_at": utc_now(),
            "events": [event("run_completed", "执行报告已生成", status=status.value)],
        }

    def create_run(self, request: CreateRunRequest) -> dict[str, Any]:
        if len(self._threads) >= 8:
            raise ValueError("Agent 当前已有 8 个活动任务，请稍后重试")
        run_id = uuid.uuid4().hex
        self.store.create(run_id, request)
        self._cancel_events[run_id] = threading.Event()
        self._start(run_id, resume=False)
        return self.get_run(run_id)

    def _start(self, run_id: str, resume: bool) -> None:
        self.store.update(
            run_id,
            status=RunStatus.RUNNING,
            current_step="resuming" if resume else "starting",
            error="",
        )
        thread = threading.Thread(
            target=self._execute,
            args=(run_id, resume),
            daemon=True,
            name=f"heritage-agent-{run_id[:8]}",
        )
        self._threads[run_id] = thread
        thread.start()

    def _execute(self, run_id: str, resume: bool) -> None:
        config = {"configurable": {"thread_id": run_id}}
        if resume:
            self._cancel_events.setdefault(run_id, threading.Event()).clear()
        try:
            checkpoint = self.graph.get_state(config)
            input_state = None if resume and checkpoint.values else initial_state(run_id, self.store.request(run_id))
            result = self.graph.invoke(input_state, config)
            final_status = result.get("status", RunStatus.COMPLETED.value)
            self.store.update(
                run_id,
                status=final_status,
                current_step=result.get("current_step", "completed"),
            )
        except RunCancelled:
            self.store.update(run_id, status=RunStatus.CANCELLED, current_step="cancelled")
        except Exception as exc:
            self.store.update(
                run_id,
                status=RunStatus.FAILED,
                current_step="failed",
                error=f"{type(exc).__name__}: {str(exc)[:400]}",
            )
        finally:
            self._threads.pop(run_id, None)

    def _checkpoint_values(self, run_id: str) -> dict[str, Any]:
        state = self.graph.get_state({"configurable": {"thread_id": run_id}})
        return dict(state.values)

    def get_run(self, run_id: str) -> dict[str, Any]:
        metadata = self.store.get(run_id)
        state = self._checkpoint_values(run_id)
        return {
            "runId": run_id,
            "goal": metadata["goal"],
            "status": metadata["status"],
            "plannerMode": state.get("planner_mode", "PENDING"),
            "plannerWarning": state.get("planner_warning", ""),
            "currentStep": metadata["current_step"],
            "decision": state.get("decision", {}),
            "plan": state.get("plan", []),
            "research": state.get("research", {}),
            "recommendation": state.get("recommendation", {}),
            "verification": state.get("verification", {}),
            "report": state.get("report", {}),
            "citations": state.get("citations", []),
            "metrics": state.get("metrics", {}),
            "events": state.get("events", []),
            "traces": state.get("traces", []),
            "createdAt": metadata["created_at"],
            "updatedAt": metadata["updated_at"],
            "completedAt": state.get("completed_at"),
            "error": metadata["error"],
        }

    def list_runs(self, limit: int = 20) -> list[dict[str, Any]]:
        return [self.get_run(row["run_id"]) for row in self.store.list(limit)]

    def cancel_run(self, run_id: str) -> dict[str, Any]:
        metadata = self.store.get(run_id)
        if metadata["status"] in {RunStatus.RUNNING, RunStatus.QUEUED, RunStatus.CANCELLING}:
            self._cancel_events.setdefault(run_id, threading.Event()).set()
            self.store.update(run_id, status=RunStatus.CANCELLING, current_step="cancelling")
        return self.get_run(run_id)

    def resume_run(self, run_id: str) -> dict[str, Any]:
        metadata = self.store.get(run_id)
        if metadata["status"] not in {RunStatus.CANCELLED, RunStatus.FAILED}:
            raise ValueError("Only cancelled or failed runs can be resumed")
        if run_id in self._threads:
            raise ValueError("Run is still stopping")
        self._cancel_events.setdefault(run_id, threading.Event()).clear()
        self._start(run_id, resume=True)
        return self.get_run(run_id)

    def capabilities(self, planner_mode: str) -> dict[str, Any]:
        return {
            "runtime": "LangGraph",
            "plannerMode": planner_mode,
            "durableCheckpoint": True,
            "checkpointStore": "SQLite",
            "readOnlyTools": True,
            "humanApprovalForWrites": "NOT_APPLICABLE_READ_ONLY",
            "supportedControls": ["cancel", "resume_failed_or_cancelled"],
            "tools": [
                "search_heritage_knowledge",
                "recommend_heritage_food",
                "get_knowledge_graph",
                "get_knowledge_stats",
            ],
            "mcp": {"enabled": True, "transport": "stdio", "module": "heritage_agent.mcp_server"},
        }

    def close(self) -> None:
        for cancel_event in self._cancel_events.values():
            cancel_event.set()
        for thread in list(self._threads.values()):
            thread.join(timeout=2)
        self._checkpoint_connection.close()
