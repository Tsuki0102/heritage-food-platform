# v2.0 系统架构

## 1. 总体结构

项目采用前后端分离单体架构。核心升级不是引入更多“占位中间件”，而是在可离线运行的单体中补齐检索、推荐、安全和验证闭环。

```mermaid
flowchart LR
  U[Vue 3 / Vite 8 SPA] -->|Bearer JWT| A[Spring Boot 4.2]
  A --> B[认证与用户域]
  A --> C[可信知识引擎]
  A --> D[可解释推荐]
  A --> E[商城/社区/商家/管理域]
  B --> M[(MySQL 8)]
  C --> M
  D --> M
  E --> M
  C -->|可选| Q[DashScope OpenAI 兼容接口]
  A --> P[Actuator / Prometheus]
```

- 前端：`3000`，开发代理由 Vite 转发 `/api`、`/file`、`/uploads`。
- 后端：`8088`，Java 21 + Spring Boot 4.2，启用虚拟线程。
- 数据库：MySQL 8；刷新令牌测试使用独立 H2 内存库。
- 可选外部服务：DashScope。没有密钥不会阻塞启动或本地检索。

## 2. 可信知识引擎

### 2.1 文档构建

`KnowledgeService` 在启动后读取美食数据，并通过 Caffeine 缓存索引；每道美食生成四类文档：

| Section | 内容 |
|---|---|
| 美食档案 | 名称、地域、口味、非遗级别 |
| 起源历史 | 历史与文化背景 |
| 食材组成 | 主要食材/原料 |
| 传统工艺 | 制作步骤与工艺说明 |

空内容不会进入索引。知识统计接口返回当前实际美食数、文档数和索引时间，不使用固定演示数字。

### 2.2 混合检索

`HybridRetriever` 执行以下步骤：

1. 中文文本归一化，生成单字和二字 n-gram；英文/数字按词处理。
2. BM25 负责精确词项匹配，使用文档频率与长度归一化。
3. 256 维 signed feature-hash 向量提供轻量模糊召回；它不是语义 Embedding。
4. 两路结果分别排名，以 RRF 融合，避免直接相加不可比的原始分数。
5. 命中完整美食名称时优先限定实体并加权。
6. 识别起源、食材、工艺意图；对应知识存在时优先限定到目标 section。
7. 返回融合相关度以及 BM25/向量原始信号，保留可观察性。

### 2.3 回答生成与降级

```mermaid
flowchart TD
  Q[用户问题] --> R[混合检索 TopK]
  R --> K{DashScope 已配置?}
  K -->|否| X[抽取式归纳 EXTRACTIVE_RAG]
  K -->|是| L[仅依据站内资料生成 + 引用约束]
  L -->|超时/异常| F[明确标记 EXTRACTIVE_RAG_FALLBACK]
  X --> S[回答 + 来源卡片 + traceId]
  F --> S
  L -->|成功| G[LLM_GROUNDED_RAG + 来源卡片]
```

提示词限制模型只能使用站内资料，并要求标注 `[S1]` 等来源。页面明确区分“站内检索归纳”和“大模型生成”，不会把降级结果包装成模型能力。

## 3. 可解释推荐

`RecommendationService` 使用可复现的确定性评分，而不是随机推荐：

| 信号 | 数据来源/处理 |
|---|---|
| 显式口味偏好 | 请求偏好与收藏口味标签合并 |
| 地域匹配 | 请求地域、用户地域与收藏地域 |
| 收藏相似度 | 显式收藏及历史收藏的口味/地域重合 |
| 评分置信校正 | 平均评分与评价数量的贝叶斯收缩 |
| 站内热度 | 浏览、收藏、评价数量归一化 |
| 探索价值 | 对低曝光内容保留发现机会 |

初排后通过 MMR 惩罚与已选项目相同的地域和口味，提升清单多样性。响应包含 `strategy`、`profileSummary`、`matchScore`、`reasons` 和 `signals`。

## 4. 知识图谱

`KnowledgeGraphService` 直接由数据库实体生成节点和边：

- 全景：美食、地域、风味、非遗级别。
- 单美食聚焦：额外展开食材与工艺步骤。
- 节点带稳定 ID、类型、权重和关联美食 ID；前端据此完成点击、搜索与问答联动。

## 5. 认证与授权

### 5.1 登录

1. `POST /api/auth/code` 创建一次性验证码，保存有效期、冷却时间与错误次数状态。
2. `POST /api/auth/login` 校验验证码和用户状态，读取启用角色。
3. 返回短周期 access token 与长周期 refresh token。
4. access token 包含用户 ID、手机号、角色和 `tokenType=access`。

### 5.2 刷新与撤销

- refresh token 的原文只在响应和客户端会话中出现，数据库保存 SHA-256 哈希。
- 刷新采用“查旧令牌 → 撤销旧令牌 → 保存新哈希”的旋转事务。
- 已撤销、过期或不存在的令牌均返回 401。
- 退出登录撤销当前 refresh token。
- `JwtService` 使用 Nimbus 编解码，并校验 issuer 和 tokenType。

### 5.3 请求处理顺序

```text
TraceIdFilter
  → JwtAuthenticationFilter
  → SecurityConfig 角色规则
  → PermissionInterceptor（管理端权限注解）
  → Controller
```

`SecurityConfig` 先匹配 `/api/admin/**` 和 `/api/merchant/**`，再开放普通 GET，避免宽泛规则抢先放行。身份来自 `SecurityContext` 中的 `AuthPrincipal`，不信任客户端传入的 `X-User-Id`。

> v1 的部分用户域写接口仍保留旧参数风格，不能据此宣称整个平台已完成零信任改造。后续需按资源归属逐个收紧。

## 6. 前端会话与智能页面

- `api/index.ts`：Bearer 注入、401 单航班刷新、原请求重试、失败清理会话。
- `userStore`：保存 access/refresh token 与后端角色，不再启动时清空用户，也不再接受 `test-token-*`。
- 路由守卫使用服务端角色，采用 Vue Router 返回值写法。
- `DiscoverView.vue`：知识问答、来源卡片、图谱、推荐画像和六维信号展示。
- `statisticsStore`：只校验格式，不修改后端数值；失败时不生成模拟数据。

## 7. 横切能力

| 能力 | 实现 |
|---|---|
| 请求追踪 | `TraceIdFilter`，响应头与业务响应均带 traceId |
| 限流 | Caffeine 本地分钟级窗口，问答和推荐独立计数 |
| 指标 | Actuator + Micrometer + Prometheus；问答次数与延迟 |
| 异常 | 统一 HTTP 状态、业务 code、message、path、traceId，不返回堆栈 |
| 数据 | MyBatis-Plus 3.5 分页插件及独立 JSqlParser 模块 |
| 测试 | JUnit、Mockito、H2、Vitest、vue-tsc、生产构建、GitHub Actions |

## 8. 已知边界

- 本地 Caffeine 限流不适合多实例共享，生产应替换为集中式限流。
- 当前知识库规模较小，本地索引是刻意选择；数据增长后可把 Retriever 接口替换为 Elasticsearch/OpenSearch 与真实 Embedding。
- 刷新令牌表还需定期清理长期过期记录。
- 旧库自动建表仅覆盖商家域和刷新令牌，完整环境仍建议先导入 SQL。
- 支付仍为模拟，短信需要生产服务商，AI 回答质量取决于站内资料的完整度。
