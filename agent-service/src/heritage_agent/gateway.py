from typing import Any

import httpx


class ToolGatewayError(RuntimeError):
    pass


class JavaToolGateway:
    """Allow-listed, read-only gateway to the Java business API."""

    def __init__(
        self,
        base_url: str = "http://127.0.0.1:8088",
        timeout: float = 12.0,
        transport: httpx.BaseTransport | None = None,
    ):
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout
        self.transport = transport

    def _request(self, method: str, path: str, payload: dict[str, Any] | None = None) -> dict[str, Any]:
        try:
            with httpx.Client(
                base_url=self.base_url,
                timeout=self.timeout,
                transport=self.transport,
                trust_env=False,
            ) as client:
                response = client.request(method, path, json=payload)
                response.raise_for_status()
                data = response.json()
        except (httpx.HTTPError, ValueError) as exc:
            raise ToolGatewayError(f"Java tool request failed: {type(exc).__name__}") from exc
        if not isinstance(data, dict):
            raise ToolGatewayError("Java tool returned a non-object response")
        return data

    def search_knowledge(self, question: str) -> dict[str, Any]:
        return self._request("POST", "/api/v2/knowledge/ask", {"question": question})

    def recommend(
        self,
        *,
        region: str = "",
        tastes: list[str] | None = None,
        favorite_food_ids: list[int] | None = None,
        limit: int = 5,
    ) -> dict[str, Any]:
        return self._request(
            "POST",
            "/api/v2/recommendations",
            {
                "region": region,
                "tastes": tastes or [],
                "favoriteFoodIds": favorite_food_ids or [],
                "limit": max(1, min(limit, 8)),
            },
        )

    def knowledge_graph(self, food_id: int | None = None) -> dict[str, Any]:
        suffix = f"?foodId={food_id}" if food_id is not None else ""
        return self._request("GET", f"/api/v2/knowledge/graph{suffix}")

    def knowledge_stats(self) -> dict[str, Any]:
        return self._request("GET", "/api/v2/knowledge/stats")
