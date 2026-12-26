"""Verify the real MCP stdio transport against a running Java API."""

import asyncio
import json
import os
import sys

from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client


async def main() -> None:
    environment = dict(os.environ)
    environment["HERITAGE_JAVA_API_BASE"] = "http://127.0.0.1:8088"
    parameters = StdioServerParameters(
        command=sys.executable,
        args=["-m", "heritage_agent.mcp_server"],
        env=environment,
    )
    async with stdio_client(parameters) as (read_stream, write_stream):
        async with ClientSession(read_stream, write_stream) as session:
            await session.initialize()
            tools = await session.list_tools()
            result = await session.call_tool("get_knowledge_stats", {})
            payload = json.loads(result.content[0].text)
            report = {
                "transport": "stdio",
                "tools": [tool.name for tool in tools.tools],
                "isError": result.isError if hasattr(result, "isError") else result.is_error,
                "foodCount": payload["foodCount"],
                "documentCount": payload["documentCount"],
                "retrievalStrategy": payload["retrievalStrategy"],
            }
            print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    asyncio.run(main())
