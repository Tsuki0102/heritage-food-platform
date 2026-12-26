import json

from heritage_agent import mcp_server


async def test_mcp_server_exposes_real_read_only_tools(gateway, monkeypatch):
    monkeypatch.setattr(mcp_server, "gateway", gateway)
    tools = await mcp_server.mcp.list_tools()
    names = {tool.name for tool in tools}
    assert names == {
        "search_heritage_knowledge",
        "recommend_heritage_food",
        "get_knowledge_graph",
        "get_knowledge_stats",
    }

    result = await mcp_server.mcp.call_tool(
        "search_heritage_knowledge", {"question": "北京烤鸭怎么制作？"}
    )
    assert result.is_error is False
    payload = json.loads(result.content[0].text)
    assert payload["sources"][0]["foodName"] == "北京烤鸭"
