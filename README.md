# 华韵味脉 · 非遗美食文化数字平台

> Heritage Food Platform v3.0 — 可审计的 Agentic 非遗知识研究平台

![CI](https://github.com/Tsuki0102/heritage-food-platform/actions/workflows/ci.yml/badge.svg)
![Java](https://img.shields.io/badge/Java-21-2f6f4e)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2.1-6db33f)
![Python](https://img.shields.io/badge/Python-3.13-3776ab)
![LangGraph](https://img.shields.io/badge/LangGraph-1.3-6f42c1)
![Vue](https://img.shields.io/badge/Vue-3.5-42b883)
![License](https://img.shields.io/badge/License-MIT-a83232)

在原有百科、地图、社区、商城、商家端和管理端之上，项目从参赛 Demo 演进为一套可离线验证的智能文化平台：**v2 建立可信检索、知识图谱、可解释推荐和安全链路；v3 新增 LangGraph Agent、MCP 工具服务、SQLite 持久化与可视化任务执行中心。**

![Agent 执行中心](docs/screenshots/agent-console.png)

## v3 核心：让 Agent 完成一个目标，而不只是回答一句话

用户提交“我喜欢麻辣，请推荐四川非遗美食，并介绍北京烤鸭工艺”后，Agent 会依次完成研究规划、真实知识检索、可解释推荐、证据审校和报告组装。每个节点的状态、工具输入输出、引用来源、降级模式和运行指标都可以在页面查看。

### 1. LangGraph 状态图，而不是脚本式聊天包装

```text
supervise → research → recommend（按需）→ verify → report
```

- 使用显式状态、条件路由和节点检查点组织任务。
- 默认 `RULE_BASED_SUPERVISOR` 确定性规划，离线也能完整运行。
- 可选 OpenAI 兼容模型通过 Pydantic 结构化输出决定后续节点；超时或异常明确标记 `RULE_BASED_FALLBACK`，不伪装成模型规划。
- 最终报告由真实工具结果组装，标记 `EVIDENCE_ASSEMBLED_REPORT`，不让模型补写无来源事实。

### 2. 真实工具调用与证据闭环

Agent 通过 HTTP 工具网关调用 Java 业务后端，而不是复制一份假数据：

| 工具 | Java 能力 | 用途 |
|---|---|---|
| `search_heritage_knowledge` | 混合检索 RAG | 查证历史、食材与传统工艺 |
| `recommend_heritage_food` | 六维推荐 + MMR | 按地域和口味生成可解释清单 |
| `get_knowledge_graph` | 文化知识图谱 | 获取实体关系证据 |
| `get_knowledge_stats` | 知识索引统计 | 检查实际索引状态 |

报告附 `[S1]` 引用、原文片段和完整档案链接。工具失败、资料不足和模型降级都进入显式状态；没有证据时返回 `COMPLETED_WITH_GAPS`，不会生成看似可靠的空泛结论。

### 3. 可持久化、可取消、可恢复

- LangGraph `SqliteSaver` 保存图状态检查点，运行索引保存任务、事件和原始请求。
- 支持运行中取消和从最近检查点恢复；已完成的工具调用不会重复执行。
- 服务重启后，中断任务标记为可恢复失败，历史任务和工具轨迹仍可查询。
- 限制最多 8 个活动任务，避免无边界创建后台线程。

### 4. MCP 标准工具接口

同一套只读能力以 MCP stdio 服务暴露，可供支持 MCP 的客户端接入。内部 Agent 默认直接通过 `JavaToolGateway` 调用 Java；**不会宣称每次内部调用都经过 MCP**。

```bash
cd agent-service
python -m heritage_agent.mcp_server
```

### 5. 可视化执行中心与真实评测

前端 `/agent` 提供目标提交、偏好上下文、节点时间线、运行指标、报告/工具轨迹/事件日志、历史任务、取消和恢复。`docs/agent-evaluation.json` 保存真实 Java + Agent API 回归结果，而不是手工编造的 Benchmark 数字。

## 保留并升级的 v2 智能底座

### 可信非遗知识引擎

将美食拆为档案、历史、食材、工艺四类知识文档，使用中文 n-gram、BM25、256 维 signed feature-hash 向量召回和 **RRF（Reciprocal Rank Fusion）** 融合排序；结合实体识别与问题意图路由，返回来源、检索策略、traceId 和延迟。可选 Qwen 受资料约束生成，未配置模型时明确标记 `EXTRACTIVE_RAG`。

> 当前向量是本地特征哈希向量，不是外部语义 Embedding。小语料下选择零外部检索服务、可离线复现的实现。

### 六维可解释推荐 + MMR

融合显式口味、地域、收藏相似度、评分置信校正、热度和探索价值，输出匹配度、中文理由及原始信号；使用 MMR 做地域/口味多样性重排，不冒充数据不足的协同过滤或深度学习推荐。

### 文化知识图谱

由真实数据构建“美食—地域—风味—非遗级别”网络，聚焦单道美食时展开食材与工艺步骤，支持 ECharts 缩放、拖拽和问答联动。

### 认证、安全与真实统计

- JWT access/refresh 双令牌，refresh token 仅存 SHA-256 哈希，每次旋转撤销旧令牌，重放返回 401。
- 服务端 RBAC 保护管理端和商家端，验证码具备有效期、重发冷却与错误次数限制。
- 管理端统计来自 MySQL 聚合，不使用随机趋势、随机榜单或前端数值修正；CSV 导出带 UTF-8 BOM。

## 技术栈

| 层级 | v3.0 选型 |
|---|---|
| Agent | Python 3.13、LangGraph 1.3、Pydantic 2、SQLite Checkpoint、结构化规划、显式降级 |
| 工具协议 | MCP 2.x stdio、结构化工具输入输出、FastAPI 任务 API |
| 前端 | Vue 3.5、Vite 8、TypeScript 5.9、Pinia 4、Vue Router 5、Element Plus、ECharts 6、Vitest 5 |
| 后端 | Java 21、Spring Boot 4.2、Spring Security、Nimbus JWT、虚拟线程 |
| 智能底座 | 本地 BM25 + 特征哈希向量 + RRF、MMR、可选 DashScope / Qwen |
| 数据 | MySQL 8、MyBatis-Plus 3.5、SQLite（Agent 运行状态）、H2（认证测试） |
| 工程质量 | Jakarta Validation、Actuator、Prometheus、Caffeine 限流、pytest、JaCoCo、GitHub Actions |

## 系统结构

```mermaid
flowchart LR
  U[Vue 3 Agent 执行中心] -->|/agent-api| G[FastAPI Agent Service]
  G --> L[LangGraph 状态图]
  L --> T[只读 Tool Gateway]
  T -->|HTTP| J[Spring Boot 4.2]
  J --> K[混合检索 RAG / 知识图谱]
  J --> R[六维推荐 + MMR]
  J --> M[(MySQL 8)]
  L --> S[(SQLite Checkpoint)]
  MCP[MCP Client] -->|stdio| X[MCP Tool Server]
  X --> T
  G -.可选结构化规划.-> Q[OpenAI 兼容模型]
```

## 快速开始

### 环境

- JDK 21+、Maven 3.9+
- Node.js 22+
- Python 3.11+（本地验收使用 3.13）
- MySQL 8+
- **无需** Redis、Elasticsearch、Neo4j 或 Docker

### 1. 初始化数据库

```sql
CREATE DATABASE feiyi_food_platform DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

```bash
mysql -uroot -p feiyi_food_platform < sql/feiyi_food_platform.sql
```

### 2. 启动 Java 业务后端

```bash
cd backend
mvn spring-boot:run
```

默认 `http://localhost:8088`，健康检查 `/actuator/health`。

### 3. 启动 Agent 服务

Windows PowerShell：

```powershell
cd agent-service
python -m venv .venv
.venv\Scripts\python -m pip install -e ".[test]"
.venv\Scripts\python -m uvicorn heritage_agent.main:app --host 127.0.0.1 --port 8090
```

默认 `http://localhost:8090`，健康检查 `/actuator/health`。复制 `.env.example` 可查看 Java 地址、SQLite 和可选模型配置；无模型 Key 也能运行完整工具闭环。

### 4. 启动前端

```bash
cd frontend
npm ci
npm run dev
```

- 首页：`http://localhost:3000`
- **智研 Agent：`http://localhost:3000/agent`**
- 寻味智境：`http://localhost:3000/discover`
- 管理端：`http://localhost:3000/admin`

本地体验登录时，验证码由后端返回并自动填入；生产必须关闭该行为并接入真实短信服务。

| 角色 | 演示手机号 |
|---|---|
| 管理员 | `13800138000` |
| 普通用户 | `13800138002` |

### 可选：启用大模型

配置 `DASHSCOPE_API_KEY` 后，Java 知识问答可启用受资料约束的 Qwen 生成，Agent 可启用 OpenAI 兼容结构化规划。两项能力分别显示自己的生成/规划模式；未配置、超时或异常时均显式降级，不阻塞离线展示。

## Agent API

Agent 服务独立使用 `8090`，前端开发环境通过 `/agent-api` 代理：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/actuator/health` | Agent 健康与规划模式 |
| GET | `/v1/agent/capabilities` | 节点、工具、持久化和协议能力 |
| POST | `/v1/agent/runs` | 创建目标导向任务，返回 202 |
| GET | `/v1/agent/runs?limit=20` | 查询持久化历史任务 |
| GET | `/v1/agent/runs/{runId}` | 查询计划、事件、工具轨迹、引用和报告 |
| POST | `/v1/agent/runs/{runId}/cancel` | 请求取消运行中任务 |
| POST | `/v1/agent/runs/{runId}/resume` | 从检查点恢复已取消/失败任务 |

完整请求示例和 Java 业务接口见 [docs/api.md](docs/api.md)。

## 测试与验证

```bash
# Java：检索、推荐、JWT、刷新令牌轮换/重放、H2 持久化
cd backend && mvn test

# Agent：状态图、取消/恢复、重启恢复、API、MCP、规划器、工具网关
cd agent-service && python -m pytest -q

# 前端：严格类型检查 + 生产构建 + Vitest
cd frontend && npm run build && npm test
```

当前本地验收记录：

- Java **10 项测试通过**；Agent **11 项测试通过**；前端 **4 项测试通过**，严格类型检查和生产构建通过。
- 真实 MySQL 数据验证：18 道美食构建 72 个知识分片，检索策略为 `HYBRID_BM25_VECTOR_RRF`。
- 3 个真实 API 回归场景 **3/3 通过**；工具成功率和按计划计算的证据覆盖率均为 100%，报告见 [docs/agent-evaluation.json](docs/agent-evaluation.json)。
- MCP stdio 真实子进程调用通过，浏览器已验证目标提交、节点执行、报告、来源和真实工具 JSON 轨迹。
- GitHub Actions 分别执行 Java、Python Agent、前端构建与测试。

> 评测中的“证据覆盖率”只表示计划所需证据是否由工具返回，**不等同于通用事实准确率或大模型综合能力评分**。

## 项目结构

```text
heritage-food-platform/
├── agent-service/
│   ├── src/heritage_agent/
│   │   ├── agent.py           # LangGraph 状态图、检查点、取消/恢复、报告
│   │   ├── planner.py         # 确定性规划、可选结构化 LLM、显式降级
│   │   ├── gateway.py         # Java 只读工具网关
│   │   ├── mcp_server.py      # MCP stdio 工具服务
│   │   ├── store.py           # SQLite 运行索引
│   │   └── main.py            # FastAPI 任务 API
│   ├── tests/                 # 11 项可离线重复测试
│   └── evaluation/            # 真实 API 回归与 MCP 冒烟脚本
├── backend/
│   └── src/main/java/com/heritage/food/
│       ├── auth/              # 验证码、双令牌、刷新旋转
│       ├── security/          # JWT 与认证过滤器
│       ├── knowledge/         # 混合检索、RAG、知识图谱
│       └── recommendation/    # 六维推荐与 MMR
├── frontend/src/views/
│   ├── AgentConsoleView.vue   # Agent 可视化执行中心
│   └── DiscoverView.vue       # 检索、图谱和推荐
├── docs/                      # 架构、API、部署、评测和简历材料
└── .github/workflows/ci.yml   # Java / Python / Vue 三路 CI
```

## 简历表达与诚实边界

可直接用于简历和面试讲解的材料见 [docs/resume.md](docs/resume.md)。

当前 v3 是**单进程、只读、可审计的研究型 Agent**，不是自动修改知识库的多 Agent 生产集群。尚未实现真实语义 Embedding、多模态 OCR/ASR、Neo4j 时空图谱、工艺 What-if、自动知识写入与人工审批。MCP 当前为 stdio 接口；SQLite 适合本地持久化，不等同于分布式 durable execution。支付仍为模拟，短信未接真实服务，部分 v1 用户域写接口仍需按资源归属收紧。

## License

MIT，见 [LICENSE](LICENSE)。
