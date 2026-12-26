# 华韵味脉 · 非遗美食文化数字平台

> Heritage Food Platform v2.0 — 可信非遗知识引擎 + 可解释个性化寻味

![CI](https://github.com/Tsuki0102/heritage-food-platform/actions/workflows/ci.yml/badge.svg)
![Java](https://img.shields.io/badge/Java-21-2f6f4e)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2.1-6db33f)
![Vue](https://img.shields.io/badge/Vue-3.5-42b883)
![Vite](https://img.shields.io/badge/Vite-8-646cff)
![License](https://img.shields.io/badge/License-MIT-a83232)

在原有百科、地图、社区、商城、商家端和管理端之上，v2.0 将项目从“页面丰富的参赛 Demo”升级为“有可信 AI 检索、有算法解释、有真实安全链路、有自动化测试的全栈作品”。

![寻味智境](docs/screenshots/discover.png)

## 核心亮点

### 1. 可信非遗知识引擎，而不是单次 Prompt 调用

- 将每道美食拆成 **美食档案、起源历史、食材组成、传统工艺** 四类知识文档；索引完全由数据库内容构建。
- 中文单字/二字 n-gram + BM25 + 256 维 signed feature-hash 向量召回，再使用 **RRF（Reciprocal Rank Fusion）** 融合排序。
- 识别“起源 / 食材 / 制作”问题意图，避免工艺问题被历史或食材片段抢占。
- 回答返回 `[S1]` 来源编号、原文片段、相关度、检索策略、traceId 与延迟，可跳回完整档案。
- 配置 DashScope 后走 OpenAI 兼容协议生成受资料约束的回答；未配置密钥时明确标记 `EXTRACTIVE_RAG`，模型异常时明确降级，不伪装成生成结果。

> 这里的“向量召回”是本地特征哈希向量，不是外部语义 Embedding 模型。该方案零外部检索服务、可离线运行，也便于单元测试与简历讲清算法过程。

### 2. 可解释个性化寻味

每条推荐都给出匹配度和中文理由，展示六维原始信号：

`显式口味偏好 · 地域匹配 · 收藏相似度 · 评分置信校正 · 站内热度 · 探索价值`

排序后使用 **MMR（Maximal Marginal Relevance）** 做地域/口味多样性重排，减少同类扎堆。当前实现不冒充“协同过滤”或“深度学习推荐”，没有足够行为数据时也能给出可验证、可解释的结果。

### 3. 可交互文化知识图谱

从真实美食数据构建“美食—地域—风味—非遗级别”关系网络；聚焦单道美食时展开食材和工艺步骤。前端使用 ECharts，支持缩放、拖拽、节点点击与问答联动。

### 4. 真实认证与安全边界

- 手机验证码有效期、重发冷却、错误次数限制。
- Spring Security + JWT access token；refresh token 仅保存 SHA-256 哈希。
- 刷新令牌每次旋转，旧令牌立即撤销，重放返回 401；退出登录可撤销。
- 管理端/商家端由服务端角色保护，不再信任 `X-User-Id` 或前端手机号判断。
- 前端统一 Bearer 注入、401 刷新重试、会话持久化，清除旧版 `test-token-*` 伪造登录态。

### 5. 真实统计，不再“编数据”

总览、用户趋势、地域/口味分布、社区小时活跃度和热门榜单均来自 MySQL 聚合。移除数量区间夹取、随机榜单、随机趋势及前端“合理性修正”；接口失败显示错误和空状态。CSV 导出带 UTF-8 BOM，可直接用 Excel 打开。

## 技术栈

| 层级 | v2.0 选型 |
|---|---|
| 前端 | Vue 3.5、Vite 8、TypeScript 5.9、Pinia 4、Vue Router 5、Element Plus、ECharts 6、Vitest 5 |
| 后端 | Java 21、Spring Boot 4.2、Spring Security、OAuth2 JOSE / Nimbus JWT、虚拟线程 |
| 数据 | MySQL 8、MyBatis-Plus 3.5、H2（认证测试） |
| 智能模块 | 本地 BM25 + 特征哈希向量 + RRF、可选 DashScope / Qwen、MMR 多样性推荐 |
| 工程质量 | Jakarta Validation、Actuator、Micrometer + Prometheus、Caffeine 限流、JaCoCo、GitHub Actions |

## 快速开始

### 环境

- JDK 21+
- Maven 3.9+
- Node.js 22+
- MySQL 8+
- **无需** Redis、Elasticsearch 或 Docker

### 1. 初始化数据库

```sql
CREATE DATABASE feiyi_food_platform DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

```bash
mysql -uroot -p feiyi_food_platform < sql/feiyi_food_platform.sql
```

旧库升级时，刷新令牌表会在首次启动自动创建。若沿用 v1 数据库且演示账号被停用，可仅启用演示账号：

```sql
UPDATE tb_user SET status = 1 WHERE phone IN ('13800138000', '13800138002');
UPDATE tb_user SET is_admin = 1 WHERE phone = '13800138000';
```

### 2. 启动后端

```bash
cd backend
mvn spring-boot:run
```

默认端口 `8088`，健康检查：`http://localhost:8088/actuator/health`。

### 3. 启动前端

```bash
cd frontend
npm ci
npm run dev
```

访问：

- 首页：`http://localhost:3000`
- 寻味智境：`http://localhost:3000/discover`
- 管理端：`http://localhost:3000/admin`

本地体验登录时，验证码由后端返回并自动填入；生产必须关闭该行为并接入真实短信服务。

| 角色 | 演示手机号 |
|---|---|
| 管理员 | `13800138000` |
| 普通用户 | `13800138002` |

### 4. 可选：启用大模型回答

复制 `backend/src/main/resources/application-local.yml.example` 为同目录 `application-local.yml`，填入自己的 DashScope Key；该文件已被 Git 忽略。也可使用环境变量：

```powershell
$env:DASHSCOPE_API_KEY = "sk-your-key"
```

不配置也能完整体验混合检索、来源引用、图谱和推荐。

## 核心 API

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/code` | 发送验证码 |
| POST | `/api/auth/login` | 登录并签发双令牌 |
| POST | `/api/auth/refresh` | 旋转刷新令牌 |
| POST | `/api/auth/logout` | 撤销刷新令牌 |
| GET | `/api/auth/me` | 当前用户与角色 |
| POST | `/api/v2/knowledge/ask` | 带来源的混合检索问答 |
| GET | `/api/v2/knowledge/graph` | 文化知识图谱 |
| GET | `/api/v2/knowledge/stats` | 知识索引状态 |
| POST | `/api/v2/recommendations` | 六维可解释推荐 + MMR |
| GET | `/api/admin/statistics/overview` | 真实统计总览（管理员） |
| GET | `/actuator/prometheus` | Prometheus 指标 |

完整接口和响应示例见 [docs/api.md](docs/api.md)。

## 测试与验证

```bash
# 后端：检索、推荐、JWT、刷新令牌轮换/重放、H2 持久化
cd backend
mvn test

# 前端：严格类型检查 + 生产构建 + Vitest
cd frontend
npm run build
npm test
```

本次 v2.0 本地验收：

- 后端 **10 项测试通过**，前端 **2 项测试通过**；严格类型检查和生产构建通过。
- 使用真实 MySQL 数据验证：18 道美食构建 72 个知识分片，图谱、推荐、问答均可运行。
- 管理接口未登录返回 401，普通用户越权返回 403，旧刷新令牌重放返回 401。
- 浏览器实测寻味智境页面、知识问答、来源卡片、图谱联动和推荐清单。
- CI 在 master/main 推送及 Pull Request 时自动执行同样的构建和测试。

## 项目结构

```text
heritage-food-platform/
├── backend/
│   ├── src/main/java/com/heritage/food/
│   │   ├── auth/             # 验证码、登录、刷新令牌旋转
│   │   ├── security/         # JWT 编解码与认证过滤器
│   │   ├── knowledge/        # 混合检索、RAG、知识图谱
│   │   ├── recommendation/   # 六维推荐与 MMR
│   │   ├── config/           # 安全、异常、追踪、跨域配置
│   │   └── ...               # 原有用户/美食/商城/社区/商家域
│   └── src/test/             # 核心算法与认证测试
├── frontend/
│   └── src/
│       ├── views/DiscoverView.vue
│       ├── components/KnowledgeGraph.vue
│       ├── api/intelligenceApi.ts
│       └── stores/           # 真实会话与真实统计
├── docs/                     # 架构、接口、开发、部署文档
├── sql/                      # MySQL 初始化脚本
└── .github/workflows/ci.yml
```

## 简历表达与后续边界

可直接用于简历的项目描述见 [docs/resume.md](docs/resume.md)。

**诚实边界：** 当前是适合作品展示和本地部署的 v2.0。支付仍为模拟状态机；部分 v1 用户域写接口还保留旧的 `userId` 参数风格，尚未全部完成主体归属改造；生产上线前还需接入短信、限流共享存储、刷新令牌清理任务、完整迁移工具，并全面收紧旧接口。未配置模型密钥时不会声称使用了大模型。

## License

MIT，见 [LICENSE](LICENSE)。
