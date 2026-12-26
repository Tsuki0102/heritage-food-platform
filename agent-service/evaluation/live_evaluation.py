"""Live Agent regression checks against a running Java API and Agent service."""

import argparse
import json
import time
from datetime import UTC, datetime
from pathlib import Path

import httpx

TERMINAL = {"COMPLETED", "COMPLETED_WITH_GAPS", "FAILED", "CANCELLED"}


def execute_case(client: httpx.Client, base_url: str, case: dict) -> dict:
    created = client.post(f"{base_url}/v1/agent/runs", json={"goal": case["goal"], "context": case["context"]})
    created.raise_for_status()
    run_id = created.json()["runId"]
    deadline = time.monotonic() + 30
    while time.monotonic() < deadline:
        response = client.get(f"{base_url}/v1/agent/runs/{run_id}")
        response.raise_for_status()
        run = response.json()
        if run["status"] in TERMINAL:
            break
        time.sleep(0.15)
    else:
        raise TimeoutError(f"Agent run timed out: {case['name']}")

    actual_tools = [trace["tool"] for trace in run["traces"]]
    citation_names = [source["foodName"] for source in run["citations"]]
    recommendation_names = [item["name"] for item in run.get("recommendation", {}).get("items", [])]
    checks = {
        "completed": run["status"] == "COMPLETED",
        "required_tools": actual_tools == case["requiredTools"],
        "citation": case["expectedCitation"] in citation_names,
        "evidence_coverage": run["metrics"]["evidenceCoverage"] >= case["minimumEvidenceCoverage"],
        "tool_success": run["metrics"]["toolSuccessRate"] == 1.0,
    }
    if "expectedRecommendation" in case:
        checks["recommendation"] = case["expectedRecommendation"] in recommendation_names
    return {
        "name": case["name"],
        "runId": run_id,
        "passed": all(checks.values()),
        "checks": checks,
        "actualTools": actual_tools,
        "citations": citation_names,
        "recommendations": recommendation_names,
        "metrics": run["metrics"],
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--agent-url", default="http://127.0.0.1:8090")
    parser.add_argument("--java-url", default="http://127.0.0.1:8088")
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    cases = json.loads((Path(__file__).parent / "cases.json").read_text(encoding="utf-8"))
    java_url = args.java_url.rstrip("/")
    with httpx.Client(timeout=15, trust_env=False) as client:
        java_health = client.get(f"{java_url}/actuator/health")
        java_health.raise_for_status()
        if java_health.json().get("status") != "UP":
            raise RuntimeError(f"Java API is not healthy: {java_health.text}")
        results = [execute_case(client, args.agent_url.rstrip("/"), case) for case in cases]
    report = {
        "suite": "heritage-agent-live-regression",
        "executedAt": datetime.now(UTC).isoformat(),
        "agentUrl": args.agent_url,
        "javaUrl": args.java_url,
        "javaStatus": java_health.json()["status"],
        "total": len(results),
        "passed": sum(result["passed"] for result in results),
        "passRate": round(sum(result["passed"] for result in results) / len(results), 4),
        "averageEvidenceCoverage": round(
            sum(result["metrics"]["evidenceCoverage"] for result in results) / len(results), 4
        ),
        "averageToolSuccessRate": round(
            sum(result["metrics"]["toolSuccessRate"] for result in results) / len(results), 4
        ),
        "methodology": "真实 Java API + 真实 Agent API；核对必需工具、来源实体、推荐实体与运行指标，不等同于通用事实准确率。",
        "results": results,
    }
    rendered = json.dumps(report, ensure_ascii=False, indent=2)
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(rendered + "\n", encoding="utf-8")
    print(rendered)
    if report["passed"] != report["total"]:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
