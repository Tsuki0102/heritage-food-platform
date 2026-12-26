# Heritage Agent Service

v3.0 目标导向的非遗研究 Agent。它把 Java 后端的可信检索、可解释推荐、知识图谱和统计能力组织成一个可观察、可持久化、可取消/恢复的执行闭环。

## 能做什么

输入：

```text
我喜欢麻辣，请推荐四川非遗美食，并介绍北京烤鸭工艺
```

执行：

```text
supervise → research → recommend → verify → report
```

输出包含执行计划、真实工具轨迹、来源引用、推荐清单、审校结果、运行指标和最终报告。没有模型密钥也可以运行；默认规划器不是大模型，页面和 API 会明确显示 `RULE_BASED_SUPERVISOR`。

## 本地启动

前置条件：Java 业务服务已在 `http://127.0.0.1:8088` 运行，Python 3.11+。

Windows PowerShell：

```powershell
cd agent-service
python -m venv .venv
.venv\Scripts\python -m pip install -e ".[test]"
.venv\Scripts\python -m uvicorn heritage_agent.main:app --host 127.0.0.1 --port 8090
```

Linux / macOS：

```bash
cd agent-service
python -m venv .venv
.venv/bin/python -m pip install -e ".[test]"
.venv/bin/python -m uvicorn heritage_agent.main:app --host 127.0.0.1 --port 8090
```

健康检查：

```bash
curl http://127.0.0.1:8090/actuator/health
```

## 配置

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `HERITAGE_JAVA_API_BASE` | `http://127.0.0.1:8088` | Java 工具网关地址 |
| `HERITAGE_DATABASE_PATH` | `data/agent_runs.db` | 运行索引和 LangGraph 检查点 SQLite 文件 |
| `HERITAGE_LLM_API_KEY` / `DASHSCOPE_API_KEY` | 空 | 可选；配置后启用结构化 LLM 规划 |
| `HERITAGE_LLM_BASE_URL` | DashScope OpenAI 兼容地址 | 可替换为其他 OpenAI 兼容端点 |
| `HERITAGE_LLM_MODEL` | `qwen-plus` | 规划模型 |
| `HERITAGE_CORS_ORIGINS` | 本地 3000/5173 | 逗号分隔的前端来源 |

完整示例见 `.env.example`。真实密钥不要写入仓库。模型只负责结构化规划；最终事实报告由工具结果组装。

## API 示例

创建任务：

```bash
curl -X POST http://127.0.0.1:8090/v1/agent/runs \
  -H "Content-Type: application/json" \
  -d '{
    "goal": "我喜欢麻辣，请推荐四川非遗美食，并介绍北京烤鸭工艺",
    "context": {"region": "四川", "tastes": ["麻辣"], "limit": 3}
  }'
```

查询和控制：

```text
GET  /v1/agent/capabilities
GET  /v1/agent/runs?limit=20
GET  /v1/agent/runs/{runId}
POST /v1/agent/runs/{runId}/cancel
POST /v1/agent/runs/{runId}/resume
```

任务终态：

- `COMPLETED`：计划所需证据均已获得。
- `COMPLETED_WITH_GAPS`：执行结束，但存在无资料或未满足的证据需求。
- `CANCELLED`：用户取消，可从检查点恢复。
- `FAILED`：工具、模型或运行异常；服务重启后的中断任务也会进入此状态并允许恢复。

## MCP stdio

```bash
# 已安装当前包后
python -m heritage_agent.mcp_server

# 或直接使用脚本入口
heritage-agent-mcp
```

暴露四个只读工具：

- `search_heritage_knowledge`
- `recommend_heritage_food`
- `get_knowledge_graph`
- `get_knowledge_stats`

内部 Agent 默认使用 `JavaToolGateway` 直接调用 Java；MCP 是同一能力的标准外部接口，不是内部调用的强制中转。

## 测试与真实回归

```bash
# 离线单元/集成测试：Mock Java Gateway，不依赖本机 MySQL
python -m pytest -q

# 真实 MCP stdio 子进程冒烟，需要 Java 8088 在线
python -m evaluation.mcp_smoke

# 真实 Java + Agent API 回归，需要 8088/8090 在线
python -m evaluation.live_evaluation \
  --agent-url http://127.0.0.1:8090 \
  --java-url http://127.0.0.1:8088 \
  --output ../docs/agent-evaluation.json
```

测试覆盖研究、推荐、无证据降级、取消后恢复、服务重启恢复、API、MCP、规划器和 Java 网关。真实回归指标只表示工具执行与计划证据覆盖情况，不等同于通用事实准确率。

## 设计边界

- 单进程 FastAPI + 后台线程，最多 8 个活动任务；不是分布式 worker 集群。
- SQLite 提供本地持久化，不等同于分布式 durable execution。
- 工具当前全部只读，不自动写入知识库或用户数据。
- 默认是确定性规划，配置模型后才使用 LLM；模型异常会显式降级。
- MCP 当前为 stdio，不是带认证的远程 MCP 服务。
- 不包含多模态 OCR/ASR、时空图谱、工艺仿真或自动知识审批。
