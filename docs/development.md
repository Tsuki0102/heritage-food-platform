# v2.0 开发指南

## 1. 本地工作流

1. 按 [deployment.md](deployment.md) 准备 JDK 21、Node 22、Maven 和 MySQL 8。
2. 后端运行 `mvn spring-boot:run`，前端运行 `npm run dev`。
3. 提交前执行 `mvn test`、`npm run build`、`npm test`。
4. 数据库结构变更同步到 `sql/feiyi_food_platform.sql`；不要只依赖启动时自动建表。
5. 真实密钥只放环境变量或被 Git 忽略的 `application-local.yml`。

## 2. 核心代码导航

| 需求 | 入口 |
|---|---|
| 调整验证码/登录/刷新 | `backend/.../auth/` |
| 调整 JWT 和认证过滤器 | `backend/.../security/` |
| 调整角色保护/CORS | `config/SecurityConfig.java`、`config/CorsConfig.java` |
| 调整混合检索 | `knowledge/HybridRetriever.java` |
| 调整回答与降级策略 | `knowledge/KnowledgeService.java`、`service/llm/HeritageLlmClient.java` |
| 调整图谱节点/边 | `knowledge/KnowledgeGraphService.java` |
| 调整推荐信号/MMR | `recommendation/RecommendationService.java` |
| 智能页面 | `frontend/src/views/DiscoverView.vue` |
| 图谱交互 | `frontend/src/components/KnowledgeGraph.vue` |
| 会话刷新 | `frontend/src/api/index.ts`、`stores/userStore.ts` |
| 管理端真实统计 | `service/impl/StatisticsServiceImpl.java`、`stores/admin/statisticsStore.ts` |

## 3. 后端约定

- 新控制器使用构造器注入和 Jakarta Validation；业务错误抛 `ApiException`，不要向客户端返回堆栈。
- 新管理/商家接口放在对应 `/api/admin`、`/api/merchant` 前缀下，由 Security 角色链保护。
- 用户身份从 `@AuthenticationPrincipal AuthPrincipal` 获取，禁止恢复 `X-User-Id` 信任。
- 新功能优先返回明确 DTO；旧实体直接返回的模式逐步迁移，避免一次大范围不兼容重写。
- 所有 AI 输出必须保留来源和生成模式，模型不可用时明确降级。
- 统计必须来自数据库聚合，禁止为了“好看”补随机数或强制夹到预设区间。

## 4. 前端约定

- `api/index.ts` 响应拦截器已返回业务数据，调用方不要再取 `.data`。
- 新请求模块给 `api.get/post` 标注返回类型；组件事件使用 `Event` 并正确收窄 `target`。
- 路由鉴权使用返回值的 Vue Router 守卫，管理员判断读取后端 `roles`。
- `strict` 保持开启。历史未使用变量检查暂关闭，新增代码不要继续增加 `any`。
- 图片路径统一使用 `resolveAvatarUrl`，不要硬编码后端主机地址。
- 新智能模块需要同时展示“结果”和“依据”：来源、理由、信号或降级状态。

## 5. 测试策略

### 后端

- 检索：中文 n-gram、完整菜名、空查询、工艺/历史/食材意图。
- 推荐：显式偏好、空知识库、默认参数、六维信号和理由完整性。
- 认证：JWT 类型隔离、非法 token、刷新旋转、撤销、过期与重放。
- 数据库：刷新令牌测试使用 H2 MySQL 模式，不依赖开发者本机数据。

### 前端

- `vue-tsc --noEmit` 必须通过。
- 核心纯函数使用 Vitest；页面变更至少进行一次真实浏览器交互验证。
- 生产构建不能只运行 `vite build` 而跳过类型检查。

## 6. 后续迭代优先级

| 优先级 | 事项 | 目标 |
|---|---|---|
| 高 | 收紧 v1 用户域写接口 | 从认证主体获取用户并校验资源归属，移除任意 userId 操作 |
| 高 | 接入短信与生产密钥管理 | 关闭 devCode，替换本地演示管理员策略 |
| 高 | 数据迁移工具 | 引入 Flyway/Liquibase，替代散落自动建表 |
| 中 | 集中式限流与验证码状态 | 支持多实例部署和共享限流 |
| 中 | 知识资料治理 | 增加资料审核、来源 URL、版本和引用时间 |
| 中 | 检索可替换实现 | 数据量增长后接 OpenSearch/Embedding，保留当前离线 Retriever |
| 中 | 推荐评估 | 增加离线 Recall/NDCG、多样性及覆盖率指标，再考虑学习排序 |
| 低 | 清理历史前端模拟交互 | 将社区 localStorage 交互逐步迁移到后端 |

## 7. 提交规范建议

- `feat:` 新能力，`fix:` 缺陷修复，`refactor:` 重构，`test:` 测试，`docs:` 文档。
- 一个提交聚焦一个可验证主题，不提交 `target/`、`dist/`、`node_modules/`、本地上传和私密配置。
- 简历中的每项技术描述都应能定位到代码、测试或运行结果。
