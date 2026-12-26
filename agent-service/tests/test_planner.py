from heritage_agent.domain import PlanDecision, PlannerResult, RunContext
from heritage_agent.planner import DeterministicPlanner, FallbackPlanner


def test_deterministic_planner_extracts_explicit_preferences():
    result = DeterministicPlanner().plan("推荐一些四川麻辣美食", RunContext(limit=3))
    assert result.mode == "RULE_BASED_SUPERVISOR"
    assert result.decision.include_recommendation is True
    assert result.decision.region == "四川"
    assert result.decision.tastes == ["麻辣"]
    assert result.decision.limit == 3


def test_model_failure_has_visible_fallback():
    class BrokenPlanner:
        def plan(self, goal, context):
            raise TimeoutError("simulated")

    result = FallbackPlanner(BrokenPlanner()).plan("北京烤鸭历史", RunContext())
    assert result.mode == "RULE_BASED_FALLBACK"
    assert "TimeoutError" in result.warning
    assert isinstance(result.decision, PlanDecision)
    assert isinstance(result, PlannerResult)
