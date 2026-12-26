import json

import httpx
import pytest

from heritage_agent.gateway import JavaToolGateway, ToolGatewayError


def test_gateway_uses_structured_java_contracts():
    requests = []

    def handler(request: httpx.Request) -> httpx.Response:
        requests.append(request)
        if request.url.path == "/api/v2/knowledge/ask":
            return httpx.Response(200, json={"answer": "ok", "sources": []})
        if request.url.path == "/api/v2/recommendations":
            return httpx.Response(200, json={"items": []})
        return httpx.Response(404)

    gateway = JavaToolGateway(transport=httpx.MockTransport(handler))
    assert gateway.search_knowledge("北京烤鸭")["answer"] == "ok"
    assert gateway.recommend(region="四川", tastes=["麻辣"], limit=3)["items"] == []
    payload = json.loads(requests[1].content)
    assert payload == {"region": "四川", "tastes": ["麻辣"], "favoriteFoodIds": [], "limit": 3}


def test_gateway_does_not_leak_network_details():
    gateway = JavaToolGateway(transport=httpx.MockTransport(lambda _: httpx.Response(503)))
    with pytest.raises(ToolGatewayError, match="HTTPStatusError"):
        gateway.knowledge_stats()
