from heritage_agent.agent import AgentRuntime
from heritage_agent.domain import CreateRunRequest, RunContext, RunStatus
from heritage_agent.planner import DeterministicPlanner

from conftest import wait_terminal


def test_research_run_is_grounded_and_auditable(runtime):
    snapshot = runtime.create_run(CreateRunRequest(goal="北京烤鸭怎么制作？"))
    result = wait_terminal(runtime, snapshot["runId"])

    assert result["status"] == "COMPLETED"
    assert result["plannerMode"] == "RULE_BASED_SUPERVISOR"
    assert result["report"]["generationMode"] == "EVIDENCE_ASSEMBLED_REPORT"
    assert result["citations"][0]["foodName"] == "北京烤鸭"
    assert result["metrics"] == {
        "toolSuccessRate": 1.0,
        "evidenceCoverage": 1.0,
        "citationCount": 1,
        "recommendationCount": 0,
        "toolCallCount": 1,
    }
    assert result["traces"][0]["input"]["question"] == "北京烤鸭怎么制作？"


def test_recommendation_uses_real_algorithm_output(runtime, gateway):
    request = CreateRunRequest(
        goal="我喜欢麻辣，请推荐四川非遗美食",
        context=RunContext(region="四川", tastes=["麻辣"], limit=3),
    )
    snapshot = runtime.create_run(request)
    result = wait_terminal(runtime, snapshot["runId"])

    assert result["status"] == "COMPLETED"
    assert gateway.recommend_calls == 1
    assert "四川火锅" in result["report"]["summary"]
    assert result["report"]["recommendationStrategy"] == "PREFERENCE_CONTENT_QUALITY_POPULARITY_MMR"
    assert result["metrics"]["evidenceCoverage"] == 1.0
    assert len(result["plan"]) == 4


def test_missing_evidence_is_explicitly_marked(runtime):
    snapshot = runtime.create_run(CreateRunRequest(goal="无资料的一道菜有什么历史？"))
    result = wait_terminal(runtime, snapshot["runId"])

    assert result["status"] == "COMPLETED_WITH_GAPS"
    assert result["verification"]["grounded"] is False
    assert result["metrics"]["evidenceCoverage"] == 0.0
    assert "无法形成可靠结论" in result["report"]["summary"]


def test_cancel_and_resume_does_not_repeat_completed_tool(runtime, gateway):
    gateway.block_search = True
    snapshot = runtime.create_run(CreateRunRequest(goal="北京烤鸭怎么制作？"))
    run_id = snapshot["runId"]
    assert gateway.started.wait(1)
    runtime.cancel_run(run_id)
    gateway.release.set()
    cancelled = wait_terminal(runtime, run_id)
    assert cancelled["status"] == "CANCELLED"
    assert gateway.search_calls == 1

    resume_snapshot = runtime.resume_run(run_id)
    assert resume_snapshot["status"] in {"RUNNING", "COMPLETED"}
    resumed = wait_terminal(runtime, run_id)
    assert resumed["status"] == "COMPLETED"
    assert gateway.search_calls == 1
    assert resumed["citations"][0]["foodName"] == "北京烤鸭"


def test_service_restart_marks_interrupted_run_resumable(tmp_path, gateway):
    database = tmp_path / "restart.db"
    first = AgentRuntime(
        gateway=gateway,
        planner=DeterministicPlanner(),
        database_path=database,
    )
    request = CreateRunRequest(goal="北京烤鸭怎么制作？")
    first.store.create("interrupted-run", request)
    first.store.update("interrupted-run", status=RunStatus.RUNNING, current_step="research")
    first.close()

    second = AgentRuntime(
        gateway=gateway,
        planner=DeterministicPlanner(),
        database_path=database,
    )
    try:
        interrupted = second.get_run("interrupted-run")
        assert interrupted["status"] == "FAILED"
        assert "检查点恢复" in interrupted["error"]
        second.resume_run("interrupted-run")
        resumed = wait_terminal(second, "interrupted-run")
        assert resumed["status"] == "COMPLETED"
        assert resumed["citations"][0]["foodName"] == "北京烤鸭"
    finally:
        second.close()
