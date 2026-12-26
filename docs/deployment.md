# v3.0 环境搭建与部署

## 1. 环境要求

| 组件 | 推荐版本 | 必需 | 用途 |
|---|---|---|---|
| JDK | 21+ | 是 | Java 业务后端 |
| Maven | 3.9+ | 是 | Java 构建与测试 |
| Node.js | 22+ | 是 | Vue 前端 |
| Python | 3.11+，验收使用 3.13 | 是 | LangGraph Agent / MCP |
| MySQL | 8+ | 是 | 业务数据 |
| SQLite | Python 内置 | 是 | Agent 运行索引与检查点 |
| Redis / Elasticsearch / Neo4j / Docker | 未启用 | 否 | 当前版本不依赖 |

## 2. 数据库初始化

```sql
CREATE DATABASE feiyi_food_platform DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

```bash
mysql -uroot -p feiyi_food_platform < sql/feiyi_food_platform.sql
```

初始化脚本包含演示数据和已启用的演示账号。商家域及刷新令牌的部分表会在后端启动时幂等补建；完整新环境仍建议先导入脚本。

旧 v1 数据库如果演示用户被停用，只启用需要体验的账号，不要批量修改真实用户：

```sql
UPDATE tb_user SET status = 1 WHERE phone IN ('13800138000', '13800138002');
UPDATE tb_user SET is_admin = 1 WHERE phone = '13800138000';
```

## 3. Java 配置

主配置：`backend/src/main/resources/application.yml`。
本地私密配置：复制 `application-local.yml.example` 为 `application-local.yml`；该文件已被 Git 忽略。

| 环境变量 | 本地默认 | 生产要求 |
|---|---|---|
| `MYSQL_USERNAME` | `root` | 使用最小权限独立账号 |
| `MYSQL_PASSWORD` | `123456` | 必须替换为强密码 |
| `APP_JWT_SECRET` | 明确标注仅开发使用 | 至少 32 字节的独立随机密钥 |
| `AUTH_EXPOSE_DEV_CODE` | `true` | **必须为 false** |
| `DEMO_ADMIN_PHONE` | 演示管理员手机号 | 不依赖演示手机号，使用后台角色/is_admin |
| `APP_CORS_ALLOWED_ORIGINS` | 本地 3000/5173 | 仅填写真实前端 HTTPS 来源 |
| `DASHSCOPE_API_KEY` | 空 | 可选；不配置则使用检索归纳 |
| `DASHSCOPE_MODEL` | `qwen-plus` | 可选，按账号可用模型配置 |

PowerShell 示例：

```powershell
$env:MYSQL_PASSWORD = "your-strong-password"
$env:APP_JWT_SECRET = "replace-with-a-random-secret-at-least-32-bytes"
$env:AUTH_EXPOSE_DEV_CODE = "false"
$env:APP_CORS_ALLOWED_ORIGINS = "https://your-domain.com"
$env:DASHSCOPE_API_KEY = "sk-your-key"  # 可选
```

## 4. Agent 配置

复制 `agent-service/.env.example` 查看完整示例。配置通过环境变量读取：

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `HERITAGE_JAVA_API_BASE` | `http://127.0.0.1:8088` | Java 工具网关 |
| `HERITAGE_DATABASE_PATH` | `data/agent_runs.db` | SQLite 运行数据库 |
| `HERITAGE_TOOL_TIMEOUT_SECONDS` | `12` | Java 工具调用超时（秒） |
| `HERITAGE_LLM_API_KEY` / `DASHSCOPE_API_KEY` | 空 | 可选结构化 LLM 规划 |
| `HERITAGE_LLM_BASE_URL` | DashScope OpenAI 兼容地址 | 可替换兼容端点 |
| `HERITAGE_LLM_MODEL` | `qwen-plus` | 规划模型 |
| `HERITAGE_CORS_ORIGINS` | 本地 3000/5173 | 逗号分隔来源 |

不配置模型时，Agent 使用 `RULE_BASED_SUPERVISOR`，真实检索和推荐仍完整可用。Java 回答生成和 Agent 规划可以分别降级，二者不是同一个模式字段。

## 5. 本地启动

### Java 后端

```bash
cd backend
mvn spring-boot:run
```

### Agent 服务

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

### Vue 前端

```bash
cd frontend
npm ci
npm run dev
```

访问与健康检查：

- 前端：`http://localhost:3000`
- Agent 执行中心：`http://localhost:3000/agent`
- 寻味智境：`http://localhost:3000/discover`
- Java 健康：`http://localhost:8088/actuator/health`
- Agent 健康：`http://localhost:8090/actuator/health`
- Java 指标：`http://localhost:8088/actuator/prometheus`

本地开发时验证码会显示并自动填入。管理员演示手机号 `13800138000`，普通用户 `13800138002`。

## 6. 生产构建与进程

```bash
# Java
cd backend
mvn clean package
java -jar target/heritage-food-backend-3.0.0.jar

# Agent（另一个进程）
cd ../agent-service
python -m pip install .
python -m uvicorn heritage_agent.main:app --host 127.0.0.1 --port 8090

# 前端（另一个终端）
cd ../frontend
npm ci
npm run build
npm test
# 将 dist/ 交给 Nginx 等静态服务器
```

生产启动前应确认：

- 已替换数据库密码与 JWT 密钥，`AUTH_EXPOSE_DEV_CODE=false`，并接入真实短信服务。
- Java 和 Agent CORS 仅包含正式前端来源，管理账号来自服务端角色。
- Agent 默认只绑定 `127.0.0.1`；公开访问前必须在网关增加认证、按用户限流和审计，不直接暴露 8090。
- Agent SQLite 文件位于持久化磁盘并纳入备份；多实例不能直接共享本地文件充当分布式协调。
- 不公开上传目录中的敏感文件，限制上传类型和大小。
- 按需限制 Actuator 网络暴露范围，并配置 Prometheus 采集权限。
- 旧 v1 用户域写接口完成资源归属改造后再对外开放完整业务。

## 7. Nginx 参考

```nginx
server {
    listen 80;
    server_name your-domain.com;

    root /opt/heritage/frontend/dist;
    index index.html;

    location / {
        try_files $uri $uri/ /index.html;
    }

    location /api/ {
        proxy_pass http://127.0.0.1:8088;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-Proto $scheme;
        client_max_body_size 10m;
    }

    # /agent-api/v1/agent/runs -> Agent /v1/agent/runs
    location /agent-api/ {
        proxy_pass http://127.0.0.1:8090/;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location ~ ^/(file|uploads|images)/ {
        proxy_pass http://127.0.0.1:8088;
    }
}
```

正式域名应启用 HTTPS；上述 `listen 80` 仅展示路由结构。MCP 当前为 stdio，不需要也不应配置为公开 HTTP 端口。

## 8. 验证与故障定位

真实 Agent 回归：

```bash
cd agent-service
python -m evaluation.mcp_smoke
python -m evaluation.live_evaluation \
  --agent-url http://127.0.0.1:8090 \
  --java-url http://127.0.0.1:8088 \
  --output ../docs/agent-evaluation.json
```

| 现象 | 检查 |
|---|---|
| Java 启动报数据库连接失败 | MySQL 是否启动、库是否导入、账号权限和环境变量 |
| Agent 工具全部失败 | Java 8088 是否在线、`HERITAGE_JAVA_API_BASE`、Java `/api/v2` 接口 |
| 页面 Agent 服务未连接 | Agent 8090、Vite `/agent-api` 代理、CORS 和 Nginx rewrite |
| Agent 显示规则规划 | 未配置模型 Key；这是设计的可离线模式，不是故障 |
| Agent 显示规则降级 | 检查规划模型 Key、模型权限、网络与超时；真实工具仍可运行 |
| 任务创建返回 429 | 当前已有 8 个活动任务，等待完成或取消后再提交 |
| 重启后任务显示失败 | 这是中断保护；可从最近检查点点击“恢复任务” |
| 页面空白/刷新 404 | Nginx `try_files` history 回退 |
| 登录提示验证码错误 | 是否超过 5 分钟、10 秒冷却或 5 次错误上限 |
| 刷新令牌返回 401 | 令牌是否已旋转、撤销或过期；客户端是否错误重放旧值 |
| 管理接口 401/403 | 401 检查 Bearer，403 检查用户启用角色 |
| CSV 中文乱码 | 使用带 BOM 的导出，不要用旧空字节导出接口 |

日志和 Java 错误响应带 traceId，Agent 运行带 runId、事件和工具轨迹，可用于关联问题。生产日志中不要记录 JWT、验证码、API Key 或数据库密码。
