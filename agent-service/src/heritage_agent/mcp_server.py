import asyncio
from typing import Any

from mcp.server.mcpserver import MCPServer

from .config import get_settings
from .gateway import JavaToolGateway

settings = get_settings()
gateway = JavaToolGateway(settings.java_api_base, settings.tool_timeout_seconds)
mcp = MCPServer(
    name="heritage-food-tools",
    title="华韵味脉非遗知识工具",
    instructions=(
        "只读非遗美食工具集。所有事实必须来自工具返回内容；没有来源时明确说明，"
        "不得编造历史、工艺、食材或推荐依据。"
    ),
    version="3.0.0",
)


@mcp.tool(
    name="search_heritage_knowledge",
    title="检索非遗知识",
    description="使用平台混合检索知识引擎回答问题，并返回真实来源与检索模式。",
    structured_output=True,
)
async def search_heritage_knowledge(question: str) -> dict[str, Any]:
    if not question.strip():
        raise ValueError("question cannot be empty")
    return await asyncio.to_thread(gateway.search_knowledge, question.strip()[:300])


@mcp.tool(
    name="recommend_heritage_food",
    title="可解释非遗推荐",
    description="按地域、口味和收藏调用六维可解释推荐与 MMR 多样性重排。",
    structured_output=True,
)
async def recommend_heritage_food(
    region: str = "",
    tastes: list[str] | None = None,
    favorite_food_ids: list[int] | None = None,
    limit: int = 5,
) -> dict[str, Any]:
    return await asyncio.to_thread(
        gateway.recommend,
        region=region,
        tastes=tastes or [],
        favorite_food_ids=favorite_food_ids or [],
        limit=limit,
    )


@mcp.tool(
    name="get_knowledge_graph",
    title="读取非遗知识图谱",
    description="读取全景或指定美食的食材、工艺、地域和风味关系。",
    structured_output=True,
)
async def get_knowledge_graph(food_id: int | None = None) -> dict[str, Any]:
    return await asyncio.to_thread(gateway.knowledge_graph, food_id)


@mcp.tool(
    name="get_knowledge_stats",
    title="读取知识库指标",
    description="返回知识库真实美食数、文档数和当前检索策略。",
    structured_output=True,
)
async def get_knowledge_stats() -> dict[str, Any]:
    return await asyncio.to_thread(gateway.knowledge_stats)


def main() -> None:
    mcp.run(transport="stdio")


if __name__ == "__main__":
    main()
