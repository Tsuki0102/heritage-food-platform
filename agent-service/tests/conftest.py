import threading
import time
from typing import Any

import pytest

from heritage_agent.agent import AgentRuntime
from heritage_agent.planner import DeterministicPlanner


RESEARCH_RESULT = {
    "question": "北京烤鸭怎么制作？",
    "answer": "北京烤鸭包括打气、烫皮、晾皮和烤制等工序。",
    "generationMode": "EXTRACTIVE_RAG",
    "retrievalMode": "HYBRID_BM25_VECTOR_RRF",
    "grounded": True,
    "traceId": "test-trace",
    "latencyMs": 12,
    "answeredAt": "2026-12-26T00:00:00Z",
    "sources": [
        {
            "sourceId": "food-1-process",
            "foodId": 1,
            "foodName": "北京烤鸭",
            "section": "传统工艺",
            "snippet": "打气、烫皮、晾皮和烤制",
            "url": "/food/1",
            "relevance": 0.95,
        }
    ],
}

RECOMMENDATION_RESULT = {
    "strategy": "PREFERENCE_CONTENT_QUALITY_POPULARITY_MMR",
    "profileSummary": "四川 · 麻辣",
    "items": [
        {
            "id": 2,
            "name": "四川火锅",
            "region": "四川",
            "taste": "麻辣",
            "heritageLevel": "省级",
            "coverImage": "",
            "averageScore": 4.8,
            "matchScore": 0.91,
            "reasons": ["符合麻辣偏好", "地域匹配", "评分置信度较高"],
            "signals": {"taste": 1.0, "region": 1.0},
        }
    ],
}


class FakeGateway:
    def __init__(self):
        self.search_calls = 0
        self.recommend_calls = 0
        self.started = threading.Event()
        self.release = threading.Event()
        self.block_search = False

    def search_knowledge(self, question: str) -> dict[str, Any]:
        self.search_calls += 1
        self.started.set()
        if self.block_search:
            self.release.wait(3)
        if "无资料" in question:
            return {**RESEARCH_RESULT, "answer": "", "grounded": False, "sources": []}
        return {**RESEARCH_RESULT, "question": question}

    def recommend(self, **_: Any) -> dict[str, Any]:
        self.recommend_calls += 1
        return RECOMMENDATION_RESULT

    def knowledge_graph(self, food_id: int | None = None) -> dict[str, Any]:
        return {"nodes": [], "edges": [], "foodCount": 0, "focusedFoodId": food_id}

    def knowledge_stats(self) -> dict[str, Any]:
        return {"foodCount": 18, "documentCount": 72, "retrievalStrategy": "HYBRID_BM25_VECTOR_RRF"}


@pytest.fixture
def gateway():
    return FakeGateway()


@pytest.fixture
def runtime(tmp_path, gateway):
    instance = AgentRuntime(
        gateway=gateway,
        planner=DeterministicPlanner(),
        database_path=tmp_path / "agent.db",
    )
    yield instance
    instance.close()


def wait_terminal(runtime: AgentRuntime, run_id: str, timeout: float = 5) -> dict[str, Any]:
    deadline = time.monotonic() + timeout
    terminal = {"COMPLETED", "COMPLETED_WITH_GAPS", "FAILED", "CANCELLED"}
    while time.monotonic() < deadline:
        snapshot = runtime.get_run(run_id)
        if snapshot["status"] in terminal:
            return snapshot
        time.sleep(0.02)
    raise AssertionError(f"Run did not finish: {runtime.get_run(run_id)}")
