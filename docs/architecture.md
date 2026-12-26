# v3.0 系统架构

## 1. 总体结构

v3 在 v2 前后端分离单体之上增加独立 Python Agent 服务。Java 继续拥有业务数据和核心算法，Python 只负责目标编排、运行控制、证据审校与协议适配，避免用一套 Agent 数据复制出第二个“事实源”。

```mermaid
flowchart LR
  U[Vue 3 / Vite 8 SPA] -->|Bearer JWT| J[Spring Boot 4.2 :8088]
  U -->|/agent-api| A[FastAPI Agent :8090]
  A --> G[LangGraph 状态图]
  G --> T[JavaToolGateway]
  T -->|只读 HTTP| J
  G --> S[(SQLite Checkpoint + Run Index)]
  C[MCP Client] -->|stdio| X[MCP Tool Server]
  X --> T
  A -.可选结构化规划.-> Q[OpenAI 兼容模型]
  J --> K[可信知识引擎]
  J --> R[可解释推荐]
  J --> E[认证/商城/社区/商家/管理域]
  K --> M[(MySQL 8)]
  R --> M
  E --> M
  J --> P[Actuator / Prometheus]
```

| 服务 | 职责 | 默认地址 |
|---|---|---|
| Vue SPA | 业务页面、寻味智境、Agent 执行中心 | `3000` |
| Spring Boot | 数据、认证、检索、推荐、图谱和业务接口 | `8088` |
| FastAPI Agent | 目标编排、运行控制、事件/轨迹/报告 | `8090` |
| MCP Server | 将同一 Java 工具网关暴露给 MCP 客户端 | stdio |
| MySQL | 业务事实与索引源数据 | `3306` |
| SQLite | Agent 运行索引和 LangGraph 检查点 | 本地文件 |

## 2. Agent 编排与运行控制

### 2.1 状态图

```mermaid
flowchart TD
  G[用户目标 + 偏好上下文] --> S[supervise]
  S -->|research| R[research]
  S -->|recommend| P[recommend]
  S -->|无证据需求| V[verify]
  R -->|需要推荐| P
  R --> V
  P --> V
  V --> O[report]
```

节点使用显式 `AgentState`，包含计划、答案、来源、推荐、工具轨迹、事件、审校结果、指标和报告。`supervise` 输出下一步路由；`research` 和 `recommend` 调用真实 Java 工具；`verify` 与 `report` 是确定性内部节点。

### 2.2 规划器与降级

| 模式 | 含义 |
|---|---|
| `RULE_BASED_SUPERVISOR` | 默认离线规划器，根据目标和上下文决定研究/推荐路径 |
| `LLM_STRUCTURED_PLANNER` | OpenAI 兼容模型通过 `PlanDecision` 结构化输出决定下一节点 |
| `RULE_BASED_FALLBACK` | 模型超时或异常后使用确定性规划，并记录警告 |

可选模型只决定流程，不直接生成最终事实报告。没有模型密钥时，系统仍执行真实检索和推荐，页面明确显示“未调用规划模型”。

### 2.3 证据审校与报告

- 工具输入、原始输出、状态、耗时和时间戳进入 `ToolTrace`。
- 答案中的 `[S1]` 等引用必须能映射到工具返回的来源。
- 研究计划存在但没有来源，或推荐计划存在但没有结果时，审校标记未满足项。
- 最终状态为 `COMPLETED` 或 `COMPLETED_WITH_GAPS`；异常为 `FAILED`，用户取消为 `CANCELLED`。
- 报告由工具结果组装，标记 `EVIDENCE_ASSEMBLED_REPORT`；不是另一次无约束文本生成。

运行指标的定义：

| 指标 | 计算口径 |
|---|---|
| 工具成功率 | 成功工具调用数 / 实际工具调用数 |
| 证据覆盖率 | 已获得有效证据的计划需求数 / 计划所需证据需求数 |
| 引用数 | 最终可映射来源数量 |
| 推荐数 | 推荐工具实际返回的条目数量 |

这些指标用于本次运行回归，不是通用事实准确率、模型排行榜或推荐 NDCG。

### 2.4 持久化、取消与恢复

- `RunStore` 保存任务元数据、原始请求和事件；`SqliteSaver` 保存图状态检查点。
- 两者使用同一个本地 SQLite 文件，但表职责分离。
- 取消通过运行级 `threading.Event` 在节点边界和工具返回后检查。
- 从检查点恢复时，LangGraph 不重复已经提交的检索/推荐节点。
- 服务启动时将遗留 `QUEUED/RUNNING/CANCELLING` 标记为可恢复 `FAILED`，防止进程重启后任务永远停留在运行态。
- 没有检查点的失败任务可以从原始请求重新开始。
- 当前最多 8 个活动任务；这是单进程保护，不是分布式任务队列。

### 2.5 MCP 边界

`mcp_server.py` 使用 MCP 2.x stdio 暴露四个只读工具。内部 Agent 默认直接通过 `JavaToolGateway` 调用 Java；MCP 是同一能力的外部标准接口，不是每次内部工具调用的必经链路。

当前工具没有知识写入、用户数据修改、订单或支付操作，因此不涉及自动写库审批。后续增加写工具时必须加入独立权限、人工确认和审计，不应直接复用只读边界。

## 3. 可信知识引擎

### 3.1 文档构建

`KnowledgeService` 从 MySQL 美食数据构建并缓存索引，每道美食生成四类文档：美食档案、起源历史、食材组成、传统工艺。空内容不进入索引，统计接口返回实际美食数、文档数和索引时间。

### 3.2 混合检索

`HybridRetriever` 执行：

1. 中文归一化，生成单字和二字 n-gram；英文/数字按词处理。
2. BM25 负责词项匹配，使用文档频率和长度归一化。
3. 256 维 signed feature-hash 向量提供轻量模糊召回；它不是语义 Embedding。
4. 两路结果以 RRF 按排名融合，避免直接相加不可比原始分数。
5. 完整美食名称命中时限定实体并加权。
6. 识别起源、食材、工艺意图，优先选择对应 section。
7. 返回融合相关度及 BM25/向量原始信号，保留可观察性。

### 3.3 回答生成与降级

```mermaid
flowchart TD
  Q[用户问题] --> R[混合检索 TopK]
  R --> K{DashScope 已配置?}
  K -->|否| X[EXTRACTIVE_RAG]
  K -->|是| L[仅依据站内资料生成 + 引用约束]
  L -->|超时/异常| F[EXTRACTIVE_RAG_FALLBACK]
  X --> S[回答 + 来源 + traceId]
  F --> S
  L -->|成功| G[LLM_GROUNDED_RAG + 来源]
```

Java 问答的生成模式与 Agent 的规划模式是两个独立维度，页面和 API 均分别返回。

## 4. 可解释推荐

`RecommendationService` 使用可复现的确定性评分：

| 信号 | 数据来源/处理 |
|---|---|
| 显式口味偏好 | 请求偏好与收藏口味标签合并 |
| 地域匹配 | 请求地域、用户地域与收藏地域 |
| 收藏相似度 | 显式收藏及历史收藏的口味/地域重合 |
| 评分置信校正 | 平均评分与评价数量的贝叶斯收缩 |
| 站内热度 | 浏览、收藏、评价数量归一化 |
| 探索价值 | 对低曝光内容保留发现机会 |

初排后通过 MMR 惩罚与已选项目相同的地域和口味。响应包含 `strategy`、`profileSummary`、`matchScore`、`reasons` 和 `signals`。当前行为数据不足以支撑可信的协同过滤或学习排序结论。

## 5. 知识图谱

`KnowledgeGraphService` 直接由数据库实体生成节点和边：全景包含美食、地域、风味、非遗级别；单美食聚焦额外展开食材和工艺步骤。节点带稳定 ID、类型、权重和关联美食 ID，前端支持点击、搜索与问答联动。

## 6. 认证与授权

1. 验证码保存有效期、冷却时间与错误次数状态。
2. 登录签发短周期 access token 与长周期 refresh token。
3. access token 包含用户 ID、手机号、角色和 `tokenType=access`。
4. refresh token 原文只在响应和客户端会话出现，数据库保存 SHA-256 哈希。
5. 刷新在事务中撤销旧令牌并保存新哈希；已撤销、过期或不存在的令牌返回 401。
6. `JwtService` 使用 Nimbus 编解码并校验 issuer 和 tokenType。

请求顺序：`TraceIdFilter → JwtAuthenticationFilter → SecurityConfig 角色规则 → PermissionInterceptor → Controller`。

`SecurityConfig` 先匹配 `/api/admin/**` 和 `/api/merchant/**`，身份来自 `SecurityContext` 的 `AuthPrincipal`，不信任 `X-User-Id`。部分 v1 用户域写接口仍保留旧参数风格，不能宣称整个平台已完成零信任改造。

Agent API 当前默认绑定 `127.0.0.1`，只读工具不继承用户登录态；若公开部署，应在网关增加认证、按用户限流和审计，而不是直接暴露 8090。

## 7. 前端会话与智能页面

- `api/index.ts`：Bearer 注入、401 单航班刷新、原请求重试、失败清理会话。
- `userStore`：保存 access/refresh token 与后端角色，不接受 `test-token-*`。
- `DiscoverView.vue`：知识问答、来源卡片、图谱、推荐画像和六维信号。
- `AgentConsoleView.vue`：目标/上下文提交、节点计划、实时轮询、指标、报告、工具 JSON、事件、历史任务、取消和恢复。
- `agentApi.ts` 使用独立 Axios 实例访问 `/agent-api`，不与 Java 响应拦截器混用。
- 当前运行 ID 保存在 localStorage；完整任务和轨迹以 Agent SQLite 为准，不把 localStorage 当作持久化数据库。

## 8. 横切能力

| 能力 | 实现 |
|---|---|
| 请求追踪 | Java `TraceIdFilter`；Agent 每次运行有独立 runId 和结构化事件 |
| 限流 | Java Caffeine 本地分钟窗口；Agent 8 个活动任务上限 |
| 指标 | Java Actuator/Prometheus；Agent 工具成功率、证据覆盖率和调用计数 |
| 异常 | Java 统一 HTTP/code/message/path/traceId；Agent 显式失败状态与错误信息 |
| 数据 | MyBatis-Plus、MySQL、H2 测试库；Agent SQLite |
| 测试 | JUnit、Mockito、pytest、MCP stdio、Vitest、vue-tsc、真实 API 回归、GitHub Actions |

## 9. 已知边界

- 本地 Caffeine 和 Agent 活动任务上限不适合多实例共享，生产应使用集中式限流和任务队列。
- SQLite 提供本地持久化，不等同于分布式 durable execution；多实例部署需要独立状态存储和 worker 租约。
- 当前知识库规模较小，本地 feature-hash 索引是刻意选择；数据增长后可替换 Retriever 为 OpenSearch 与真实 Embedding。
- MCP 当前为 stdio，不是带认证的远程 MCP Server。
- Agent 只做只读研究/推荐，不包含多模态 OCR/ASR、时空图谱、工艺仿真、自动写库或人工审批。
- 刷新令牌表需要定期清理长期过期记录；旧库仍建议先导入完整 SQL。
- 支付仍为模拟，短信需要生产服务商；AI 输出质量取决于站内资料完整度。
