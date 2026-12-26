import json
from typing import Protocol

from langchain_openai import ChatOpenAI

from .domain import PlanDecision, PlannerResult, RunContext


class Planner(Protocol):
    def plan(self, goal: str, context: RunContext) -> PlannerResult: ...


class DeterministicPlanner:
    """Transparent local planner used when no LLM key is configured."""

    recommendation_words = ("推荐", "喜欢", "口味", "寻味", "吃什么", "偏好")
    known_tastes = ("麻辣", "清淡", "酸甜", "香辣", "鲜", "甜", "酸", "咸", "辣")
    known_regions = (
        "北京", "四川", "湖南", "广东", "江苏", "浙江", "山东", "河南", "陕西",
        "云南", "贵州", "福建", "上海", "重庆", "天津", "湖北", "安徽", "广西",
    )

    def plan(self, goal: str, context: RunContext) -> PlannerResult:
        tastes = list(context.tastes)
        if not tastes:
            matches = [taste for taste in self.known_tastes if taste in goal]
            tastes = [
                taste for taste in matches
                if not any(taste != other and taste in other for other in matches)
            ]
        region = context.region or next((item for item in self.known_regions if item in goal), "")
        include_recommendation = bool(
            context.tastes
            or context.region
            or context.favorite_food_ids
            or any(word in goal for word in self.recommendation_words)
            or tastes
        )
        decision = PlanDecision(
            research_question=goal,
            include_recommendation=include_recommendation,
            region=region,
            tastes=tastes,
            limit=context.limit,
            rationale="根据用户目标与显式偏好选择证据检索和可解释推荐工具。",
        )
        return PlannerResult(decision=decision, mode="RULE_BASED_SUPERVISOR")


class LlmPlanner:
    def __init__(self, api_key: str, base_url: str, model: str):
        self.model = ChatOpenAI(
            model=model,
            api_key=api_key,
            base_url=base_url,
            temperature=0,
            timeout=25,
            max_retries=1,
        ).with_structured_output(PlanDecision)

    def plan(self, goal: str, context: RunContext) -> PlannerResult:
        prompt = (
            "你是非遗美食平台的任务规划器，只输出执行计划，不回答事实问题。"
            "把用户目标改写为适合站内知识检索的问题；当目标涉及口味、地域、收藏或推荐时，"
            "include_recommendation=true。不得编造食材、历史或工艺知识。"
            f"\n用户目标：{goal}\n显式上下文：{json.dumps(context.model_dump(), ensure_ascii=False)}"
        )
        decision = self.model.invoke(prompt)
        if not isinstance(decision, PlanDecision):
            decision = PlanDecision.model_validate(decision)
        return PlannerResult(decision=decision, mode="LLM_SUPERVISOR")


class FallbackPlanner:
    def __init__(self, llm: LlmPlanner | None = None):
        self.llm = llm
        self.local = DeterministicPlanner()

    def plan(self, goal: str, context: RunContext) -> PlannerResult:
        if self.llm is None:
            return self.local.plan(goal, context)
        try:
            return self.llm.plan(goal, context)
        except Exception as exc:
            fallback = self.local.plan(goal, context)
            fallback.mode = "RULE_BASED_FALLBACK"
            fallback.warning = f"规划模型不可用，已显式降级：{type(exc).__name__}"
            return fallback
