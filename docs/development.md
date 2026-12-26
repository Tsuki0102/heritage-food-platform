# v3.0 开发指南

## 1. 本地工作流

1. 按 [deployment.md](deployment.md) 准备 JDK 21、Node 22、Python 3.11+、Maven 和 MySQL 8。
2. 启动 Java `mvn spring-boot:run`、Agent `uvicorn heritage_agent.main:app`、前端 `npm run dev`。
3. 提交前执行 `mvn test`、`python -m pytest -q`、`npm run build`、`npm test`。
4. 修改真实工具行为后，额外执行 MCP stdio 冒烟和 `evaluation/live_evaluation.py`。
5. 数据库结构变更同步到 `sql/feiyi_food_platform.sql`；不要只依赖启动时自动建表。
6. 真实密钥只放环境变量或被 Git 忽略的本地配置；不要提交 `agent-service/data/`。

## 2. 核心代码导航

| 需求 | 入口 |
|---|---|
| Agent 状态图、运行控制、报告 | `agent-service/src/heritage_agent/agent.py` |
| 确定性/LLM 结构化规划与降级 | `agent-service/src/heritage_agent/planner.py` |
| Java 只读工具网关 | `agent-service/src/heritage_agent/gateway.py` |
| SQLite 运行索引 | `agent-service/src/heritage_agent/store.py` |
| MCP stdio 工具 | `agent-service/src/heritage_agent/mcp_server.py` |
| Agent FastAPI | `agent-service/src/heritage_agent/main.py` |
| Agent 执行中心 | `frontend/src/views/AgentConsoleView.vue` |
| Agent 请求与展示辅助 | `frontend/src/api/agentApi.ts`、`utils/agent.ts` |
| 调整混合检索 | `backend/.../knowledge/HybridRetriever.java` |
| 调整回答与降级 | `knowledge/KnowledgeService.java`、`service/llm/HeritageLlmClient.java` |
| 调整知识图谱 | `knowledge/KnowledgeGraphService.java` |
| 调整推荐信号/MMR | `recommendation/RecommendationService.java` |
| 验证码、JWT、RBAC | `backend/.../auth/`、`security/`、`config/SecurityConfig.java` |
| 前端会话刷新 | `frontend/src/api/index.ts`、`stores/userStore.ts` |
| 管理端真实统计 | `service/impl/StatisticsServiceImpl.java`、`stores/admin/statisticsStore.ts` |

## 3. Agent 开发约定

- Agent 不复制 Java 美食数据，不建立第二个事实源；新增智能能力优先复用明确的 Java 工具接口。
- 新工具必须定义结构化输入/输出，记录真实 `ToolTrace`，并加入 capabilities、MCP 和测试。
- 当前工具均为只读。新增写工具前必须设计独立权限、用户确认、幂等和审计，不得直接扩展为自动写库。
- 模型只通过 Pydantic 结构化输出参与规划，禁止把模型自由文本当作已验证事实。
- 无密钥、模型异常和工具异常都必须有显式模式/状态；不能静默把规则结果标成 LLM 结果。
- 报告必须能追溯到工具结果和引用。没有证据时使用 `COMPLETED_WITH_GAPS`，不要补写常识冒充站内资料。
- 新节点需要检查取消语义和检查点恢复行为；已完成的工具节点不应在恢复时重复执行。
- 运行指标必须写清计算口径，不把证据覆盖率包装成通用准确率。
- 当前并发模型是单进程后台线程 + SQLite；不要在没有 worker 租约和共享存储的情况下声称支持多实例。

## 4. Java 后端约定

- 新控制器使用构造器注入和 Jakarta Validation；业务错误抛 `ApiException`，不要向客户端返回堆栈。
- 新管理/商家接口放在 `/api/admin`、`/api/merchant` 前缀下，由 Security 角色链保护。
- 用户身份从 `@AuthenticationPrincipal AuthPrincipal` 获取，禁止恢复 `X-User-Id` 信任。
- 新功能优先返回明确 DTO；旧实体直接返回的模式逐步迁移，避免一次大范围不兼容重写。
- 所有 AI 输出保留来源和生成模式，模型不可用时明确降级。
- 统计来自数据库聚合，禁止补随机数或强制夹到预设区间。

## 5. 前端约定

- Java API 的 `api/index.ts` 响应拦截器返回业务数据；Agent 使用独立 `agentApi.ts`，不要混用响应结构。
- 新请求模块标注返回类型；组件事件使用 `Event` 并正确收窄 `target`。
- `strict` 保持开启。历史未使用变量检查暂关闭，新增代码不要继续增加 `any`。
- 智能模块同时展示“结果”和“依据”：来源、理由、信号、工具轨迹或降级状态。
- 页面区分规则规划、LLM 规划、检索归纳和 LLM 生成，不用统一“AI 已生成”模糊处理。
- 当前 runId 可放 localStorage 以恢复视图，完整任务事实必须从 Agent API 读取。
- 页面变更至少进行一次真实浏览器交互验证，并检查 console error。

## 6. 测试策略

### Agent

- 状态图：研究、推荐、双工具、无资料缺口和最终报告。
- 运行控制：取消、从检查点恢复、服务重启后中断任务可恢复。
- 协议：FastAPI 创建/查询/取消/恢复，MCP 2.x 真实 stdio 子进程。
- 规划器：确定性路径、模型异常显式降级；接入真实模型后另做联网验收，不用 mock 冒充。
- 工具网关：输入映射、超时/异常、真实 Java 响应结构。
- 真实回归：`evaluation/cases.json` 保存可重复场景，报告输出到 `docs/agent-evaluation.json`。

### Java

- 检索：中文 n-gram、完整菜名、空查询、工艺/历史/食材意图。
- 推荐：显式偏好、空知识库、默认参数、六维信号和理由完整性。
- 认证：JWT 类型隔离、非法 token、刷新旋转、撤销、过期与重放。
- 数据库：刷新令牌测试使用 H2 MySQL 模式，不依赖开发者本机数据。

### 前端

- `vue-tsc --noEmit` 必须通过，生产构建不能只运行 `vite build`。
- 核心纯函数使用 Vitest；Agent 状态、规划模式和降级展示需要测试。
- 浏览器至少验证目标提交、节点完成、报告、来源、工具轨迹和无 console error。

## 7. 后续迭代优先级

| 优先级 | 事项 | 目标 |
|---|---|---|
| 高 | 收紧 v1 用户域写接口 | 从认证主体获取用户并校验资源归属 |
| 高 | Agent 公开访问安全 | 网关认证、按用户限流、审计和远程 MCP 授权 |
| 高 | 接入短信与生产密钥管理 | 关闭 devCode，替换本地演示管理员策略 |
| 高 | 数据迁移工具 | 引入 Flyway/Liquibase，替代散落自动建表 |
| 中 | 分布式运行控制 | 共享状态、任务队列、worker 租约和幂等恢复 |
| 中 | 知识资料治理 | 增加来源 URL、版本、引用时间、人工审核和知识写工具审批 |
| 中 | 检索评估与替换实现 | 建立检索评测集，再评估 OpenSearch/真实 Embedding |
| 中 | 推荐评估 | 有足够行为数据后增加 Recall/NDCG、多样性及覆盖率 |
| 探索 | 多模态档案与工艺仿真 | 有真实语料和验证标准后增加 OCR/ASR、时空图谱和 What-if |

## 8. 提交规范

- `feat:` 新能力，`fix:` 缺陷修复，`refactor:` 重构，`test:` 测试，`docs:` 文档。
- 一个提交聚焦一个可验证主题，不提交 `target/`、`dist/`、`node_modules/`、`.venv/`、Agent SQLite、本地上传和私密配置。
- 简历中的每项技术描述都应能定位到代码、测试或运行结果。
