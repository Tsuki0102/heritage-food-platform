# REST API 接口文档

> Java 后端统一前缀 `/api`，成功时直接返回实体、列表、分页或 Map。业务异常使用对应 HTTP 状态和统一错误结构。
> Agent 服务独立使用 `8090`，路径前缀 `/v1/agent`；前端开发环境通过 `/agent-api` 代理。
> 受保护接口使用 `Authorization: Bearer <accessToken>`。管理端和商家端已启用服务端角色校验；部分 v1 用户域写接口仍待按资源归属收紧。

## 目录

- [认证](#认证-auth)
- [可信知识引擎](#可信知识引擎-v2knowledge)
- [可解释推荐](#可解释推荐-v2recommendations)
- [Agent 任务编排](#agent-任务编排-v1agent)
- [AI 讲解](#ai-讲解)
- [用户](#用户-user)
- [非遗美食](#非遗美食-food)
- [店铺](#店铺-store)
- [商城商品](#商城商品-product)
- [购物车](#购物车-cart)
- [订单](#订单-order)
- [支付](#支付-payment)
- [社区](#社区-community)
- [文件上传](#文件上传-file)
- [商家工作台](#商家工作台-merchant)
- [管理端:商家管理](#管理端商家管理-adminmerchants)
- [管理端:角色权限与系统](#管理端角色权限与系统)

---

## 认证 `/auth`

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/code` | Body `{ "phone": "13800138000" }`；创建一次性验证码 |
| POST | `/api/auth/login` | Body `{ "phone": "13800138000", "code": "123456" }`；返回双令牌和用户角色 |
| POST | `/api/auth/refresh` | Body `{ "refreshToken": "..." }`；旋转并返回新双令牌 |
| POST | `/api/auth/logout` | Body 可带 `refreshToken`；撤销当前刷新令牌 |
| GET | `/api/auth/me` | 需 Bearer；返回当前用户和启用角色 |

开发配置 `auth.expose-dev-code=true` 时，验证码接口额外返回 `devCode` 供本地体验。生产必须关闭并接入短信服务。刷新令牌只以 SHA-256 哈希保存，旧令牌重放、过期或撤销均返回 401。

## 可信知识引擎 `/v2/knowledge`

### POST `/api/v2/knowledge/ask`

```json
{ "question": "北京烤鸭怎么制作？" }
```

响应示例（字段节选）：

```json
{
  "answer": "【北京烤鸭 · 传统工艺】[S1] ...",
  "generationMode": "EXTRACTIVE_RAG",
  "retrievalMode": "HYBRID_BM25_VECTOR_RRF",
  "grounded": true,
  "traceId": "...",
  "latencyMs": 2,
  "sources": [
    {
      "sourceId": "food-4-process",
      "foodId": 4,
      "foodName": "北京烤鸭",
      "section": "北京烤鸭 · 传统工艺",
      "snippet": "经过宰杀、打气、烫皮、晾皮、烤制等多道工序。",
      "url": "/food/4",
      "relevance": 1.0
    }
  ]
}
```

`generationMode` 可能为 `EXTRACTIVE_RAG`、`LLM_GROUNDED_RAG` 或 `EXTRACTIVE_RAG_FALLBACK`。页面和调用方应据此区分本地检索归纳与大模型生成。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/v2/knowledge/graph?foodId={id}` | 全景图谱；传 foodId 时展开食材和工艺 |
| GET | `/api/v2/knowledge/stats` | 实际文档数量、索引时间和检索策略 |

## 可解释推荐 `/v2/recommendations`

### POST `/api/v2/recommendations`

```json
{
  "region": "四川",
  "tastes": ["麻辣"],
  "favoriteFoodIds": [],
  "limit": 6
}
```

可选 `userId` 用于合并用户资料与收藏偏好。响应包含 `strategy=PREFERENCE_CONTENT_QUALITY_POPULARITY_MMR`、`profileSummary` 和 `items`；每项包含 `matchScore`、中文 `reasons` 及六维 `signals`。

## Agent 任务编排 `/v1/agent`

以下接口由 Python FastAPI 服务提供，默认地址 `http://127.0.0.1:8090`，不属于 Java `/api` 前缀。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/actuator/health` | 服务状态、版本、规划模式和 SQLite 检查点标识 |
| GET | `/v1/agent/capabilities` | 状态图节点、四个只读工具及持久化/协议能力 |
| POST | `/v1/agent/runs` | 创建任务，成功返回 202 和初始运行快照 |
| GET | `/v1/agent/runs?limit=20` | 查询最近任务，`limit` 范围 1–50 |
| GET | `/v1/agent/runs/{runId}` | 查询完整运行快照 |
| POST | `/v1/agent/runs/{runId}/cancel` | 取消运行中任务 |
| POST | `/v1/agent/runs/{runId}/resume` | 恢复已取消或失败任务 |

### 创建任务

```json
{
  "goal": "我喜欢麻辣，请推荐四川非遗美食，并介绍北京烤鸭工艺",
  "context": {
    "region": "四川",
    "tastes": ["麻辣"],
    "favoriteFoodIds": [],
    "limit": 3
  }
}
```

`goal` 为 1–500 字符，`tastes` 最多 8 项，`limit` 为 1–8。活动任务达到 8 个时返回 429。

### 运行快照字段

| 字段 | 含义 |
|---|---|
| `runId` / `goal` / `context` | 运行 ID、原始目标和偏好上下文 |
| `status` / `currentStep` | `QUEUED/RUNNING/CANCELLING/COMPLETED/COMPLETED_WITH_GAPS/CANCELLED/FAILED` 与当前节点 |
| `plannerMode` | 规则规划、LLM 结构化规划或显式规则降级 |
| `plan` | 各节点名称、工具、状态和起止时间 |
| `events` | 可观察运行事件；模型降级会带 warning |
| `traces` | 每次真实工具调用的输入、原始输出、状态和耗时 |
| `answer` / `citations` / `recommendations` | 检索归纳、可映射来源和真实推荐结果 |
| `verification` | 确定性证据审校结果及未满足需求 |
| `metrics` | 工具成功率、计划证据覆盖率、引用数、推荐数和调用数 |
| `report` | `EVIDENCE_ASSEMBLED_REPORT` 报告及生成/审校模式 |

没有检索证据时不会伪造事实，最终状态为 `COMPLETED_WITH_GAPS`。运行快照中的证据覆盖率只针对当前计划，不是通用事实准确率。

### MCP

```bash
cd agent-service
python -m heritage_agent.mcp_server
```

MCP stdio 暴露 `search_heritage_knowledge`、`recommend_heritage_food`、`get_knowledge_graph`、`get_knowledge_stats` 四个只读工具。内部 Agent 默认直接调用 Java 工具网关，不宣称内部调用经过 MCP。

## AI 讲解

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/ai/food/explain?foodName={name}` | 调用通义千问,按"起源历史/制作工艺/文化价值/传承故事"四段生成讲解文本 |

## 用户 `/user`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/user` | 用户列表 |
| GET | `/api/user/{id}` | 用户详情 |
| GET | `/api/user/phone/{phone}` | 按手机号查询(前端登录的数据基础,不存在返回 404/错误) |
| POST | `/api/user` | 注册/新建用户(演示登录的自动注册即调此接口) |
| PUT | `/api/user` | 更新用户信息 |
| DELETE | `/api/user/{id}` | 删除用户 |

## 非遗美食 `/food`

| 方法 | 路径 | 参数 | 说明 |
|---|---|---|---|
| GET | `/api/food/{id}` | - | 美食详情 |
| GET | `/api/food/list` | `page`、`size` 必填;`region`、`taste`、`heritage_level`、`keyword` 可选 | 分页筛选(注意参数名为下划线 `heritage_level`) |
| GET | `/api/food/hot/list` | - | 热门美食列表 |
| GET | `/api/food/region/{region}` | - | 按地区查询 |
| GET | `/api/food/taste/{taste}` | - | 按口味查询 |
| GET | `/api/food/{id}/ratings` | - | 美食的评价列表 |
| POST | `/api/food/rating/{foodId}` | Body: `UserRating` | 提交评分/评价 |
| POST | `/api/food` | Body: `Food` | 新增(管理) |
| PUT | `/api/food` | Body: `Food` | 更新(管理) |
| DELETE | `/api/food/{id}` | - | 删除(管理) |

## 店铺 `/store`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/store/{id}` | 店铺详情(含招牌菜、活动、评价) |
| GET | `/api/store/list` | 店铺分页列表 |
| GET | `/api/store/all` | 全量列表(地图点位使用) |
| POST / PUT | `/api/store` | 新增 / 更新(管理) |
| DELETE | `/api/store/{id}` | 删除(管理) |

## 商城商品 `/product`

| 方法 | 路径 | 参数 | 说明 |
|---|---|---|---|
| GET | `/api/product/list` | `page`、`pageSize` 必填;`category`、`keyword`、`sortBy`、`sortOrder` 可选 | 分页列表(返回含 `records/total/page/pageSize/totalPages` 的包装结构) |
| GET | `/api/product/{id}` | - | 商品详情 |
| GET | `/api/product/categories` | - | 分类列表 |
| GET | `/api/product/search` | `keyword`、`page`、`pageSize` | 关键词搜索 |
| GET | `/api/product/category` | `category`、`page`、`pageSize` | 按分类查询 |
| GET | `/api/product/hot` | - | 热门商品 |
| GET | `/api/product/recommend` | - | 推荐商品 |
| POST / PUT | `/api/product` | Body: `Product` | 新增 / 更新(管理) |
| DELETE | `/api/product/{id}` | - | 删除(管理) |

## 购物车 `/cart`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/cart?userId=` | 购物车列表 |
| POST | `/api/cart` | 添加商品项 |
| PUT | `/api/cart/{id}` | 修改数量 |
| DELETE | `/api/cart/{id}` | 删除单项 |
| DELETE | `/api/cart/clear?userId=` | 清空购物车 |
| GET | `/api/cart/count?userId=` | 购物车商品计数 |

## 订单 `/order`

| 方法 | 路径 | 参数 | 说明 |
|---|---|---|---|
| POST | `/api/order?userId=` | Body: `{ items: [...], receiverName, receiverPhone, receiverAddress, remark }` | 创建订单(状态:0 待支付/1 已支付/2 已发货/3 已完成/4 已取消) |
| GET | `/api/order/list` | `userId`、`page`、`pageSize` 必填;`status` 可选 | 分页订单列表 |
| GET | `/api/order/{id}` | - | 按 ID 查询 |
| GET | `/api/order/no/{orderNo}` | - | 按订单号查询 |
| PUT | `/api/order/{id}/cancel` | - | 取消订单 |
| PUT | `/api/order/{id}/receive` | - | 确认收货 |

## 支付 `/payment`(模拟)

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/payment?userId=` | 创建支付单并模拟支付成功,支付单号规则 `PAY+时间戳+UUID`;成功后订单置为已支付 |
| GET | `/api/payment/{paymentNo}` | 按支付单号查询 |
| GET | `/api/payment/order/{orderId}` | 按订单查询支付记录 |
| DELETE | `/api/payment/{paymentNo}` | 删除支付记录 |

> 支付状态:0 待支付 / 1 成功 / 2 失败。未接入真实支付渠道,见 [architecture.md §4.2](architecture.md)。

## 社区 `/community`

| 方法 | 路径 | 参数 | 说明 |
|---|---|---|---|
| GET | `/api/community/{id}` | - | 帖子详情(含评论) |
| GET | `/api/community/list` | `page`、`size` | 分页列表 |
| GET | `/api/community/all` | - | 全量列表 |
| POST | `/api/community` | Body: `CommunityPost` | 发帖(类型:`food` 美食帖 / `store` 探店帖 / `other` 其他) |
| PUT | `/api/community` | Body: `CommunityPost` | 更新帖子 |
| DELETE | `/api/community/{id}` | - | 删除帖子 |

## 文件上传 `/file`

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/file/upload` | `multipart/form-data`,字段名 `file`;UUID 重命名保存至后端 `uploads/`,返回可直连访问的路径(如 `/file/xxx.jpg`) |

## 商家工作台 `/merchant`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/merchant/workspace?userId=` | 工作台聚合数据(店铺资料、商品/内容提交、结算、提现) |
| GET | `/api/merchant/applications/overview?userId=` | 各类申请概览 |
| POST | `/api/merchant/onboarding-applications` | 提交入驻申请 |
| POST | `/api/merchant/qualification-applications` | 提交资质/非遗认证申请 |
| POST | `/api/merchant/products` | 提交商品(待平台审核) |
| PUT | `/api/merchant/products/{id}/status` | 商家侧更新商品状态(上/下架) |
| POST | `/api/merchant/contents` | 提交内容(待平台审核,含敏感词命中标记) |
| PUT | `/api/merchant/profile` | 更新店铺资料 |
| POST | `/api/merchant/withdrawals` | 提现申请 |

## 管理端:商家管理 `/admin/merchants`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/admin/merchants/workspace` | 商家管理聚合工作台 |
| PUT | `/api/admin/merchants/accounts/{userId}/merchant-role` | 授予/撤销商家角色 |
| PUT | `/api/admin/merchants/accounts/{userId}/profile` | 调整商家档案(佣金比例、状态等) |
| PUT | `/api/admin/merchants/onboarding/{id}/review` | 入驻申请审核 |
| PUT | `/api/admin/merchants/qualifications/{id}/review` | 资质认证审核 |
| PUT | `/api/admin/merchants/settlements/{id}/status` | 结算单状态 |
| PUT | `/api/admin/merchants/withdrawals/{id}/status` | 提现审核 |
| PUT | `/api/admin/merchants/products/{id}/status` | 商品上架/下架审核 |
| PUT | `/api/admin/merchants/contents/{id}/status` | 内容审核 |
| PUT | `/api/admin/merchants/reviews/{id}/status` | 评价审核(敏感词命中处理) |
| PUT | `/api/admin/merchants/artisans/{id}/status` | 匠人认证审核 |
| POST / DELETE | `/api/admin/merchants/sensitive-words` | 敏感词库增删 |

## 管理端:角色权限与系统

**角色 `/api/admin/roles`**:列表、`{id}` 详情、新增、更新、删除;`GET /user/{userId}` 查用户角色;`POST/DELETE /user/{userId}/assign|remove` 授权/移除;`POST/DELETE /{roleId}/permissions` 绑定/解绑权限。

**权限 `/api/admin/permissions`**:列表、`{id}` 详情、新增、更新、删除;`GET /role/{roleId}`、`GET /user/{userId}` 查关联;`GET /tree` 权限树;`GET /user/{userId}/keys` 用户权限标识集合;`GET /user/{userId}/check/{permissionKey}` 权限校验。

**系统设置 `/api/admin/settings`**:`GET` 读取、`PUT` 更新(存于 `tb_settings`)。

**统计 `/api/admin/statistics`**:

| 方法 | 路径 | 参数 | 说明 |
|---|---|---|---|
| GET | `/overview` | - | 总览指标 |
| GET | `/user-trend` | `startDate`、`endDate` 可选 | 用户增长趋势 |
| GET | `/food-category` | - | 美食品类分布 |
| GET | `/user-region` | - | 用户地域分布 |
| GET | `/activity` | - | 平台活跃度 |
| GET | `/top-foods` | - | 热门美食 Top |
| GET | `/export` | `startDate`、`endDate` 可选 | 带 UTF-8 BOM 的 CSV，文件名 `heritage-statistics.csv` |

---

## 备注

1. **统一响应**:本项目管理端部分接口返回 `Page<T>` 或 Map 包装,用户端多数接口直接返回实体/列表,前端 Axios 拦截器已统一剥壳 `response.data`。
2. **鉴权**:`/api/admin/**` 要求 admin/super_admin，`/api/merchant/**` 要求 merchant 或管理角色。`PermissionInterceptor` 只从认证主体获取用户，不再读取 `X-User-Id`。旧用户域接口仍需按资源归属继续改造。
3. **错误响应示例**:

```json
{
  "timestamp": "2026-12-26T06:00:00Z",
  "status": 401,
  "code": "UNAUTHORIZED",
  "message": "登录凭证无效或已过期，请重新登录",
  "path": "/api/auth/refresh",
  "traceId": "b73f..."
}
```
