# v2.0 环境搭建与部署

## 1. 环境要求

| 组件 | 推荐版本 | 必需 |
|---|---|---|
| JDK | 21+ | 是 |
| Maven | 3.9+ | 是 |
| Node.js | 22+ | 是 |
| MySQL | 8+ | 是 |
| Redis / Elasticsearch / Docker | 未启用 | 否 |

## 2. 数据库初始化

```sql
CREATE DATABASE feiyi_food_platform DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

```bash
mysql -uroot -p feiyi_food_platform < sql/feiyi_food_platform.sql
```

初始化脚本包含演示数据和已启用的演示账号。商家域及刷新令牌的部分表会在后端启动时幂等补建；完整新环境仍建议先导入脚本。

旧 v1 数据库如果所有演示用户均为停用状态，只启用需要体验的账号即可，不要批量修改真实用户：

```sql
UPDATE tb_user SET status = 1 WHERE phone IN ('13800138000', '13800138002');
UPDATE tb_user SET is_admin = 1 WHERE phone = '13800138000';
```

## 3. 配置

主配置：`backend/src/main/resources/application.yml`。
本地私密配置：复制 `application-local.yml.example` 为 `application-local.yml`；该文件已被 Git 忽略。

| 环境变量 | 本地默认 | 生产要求 |
|---|---|---|
| `MYSQL_USERNAME` | `root` | 使用最小权限独立账号 |
| `MYSQL_PASSWORD` | `123456` | 必须替换为强密码 |
| `APP_JWT_SECRET` | 明确标注仅开发使用 | 至少 32 字节的独立随机密钥 |
| `APP_JWT_ISSUER` | `heritage-food-platform` | 设置为服务标识 |
| `AUTH_EXPOSE_DEV_CODE` | `true` | **必须为 false** |
| `APP_AUTH_ADMIN_PHONE` | 演示管理员手机号 | 不依赖演示手机号，使用后台角色/is_admin |
| `APP_CORS_ORIGINS` | 本地 3000/5173 | 仅填写真实前端 HTTPS 来源 |
| `DASHSCOPE_API_KEY` | 空 | 可选；不配置则使用检索归纳 |
| `DASHSCOPE_MODEL` | `qwen-plus` | 可选，按账号可用模型配置 |

PowerShell 示例：

```powershell
$env:MYSQL_PASSWORD = "your-strong-password"
$env:APP_JWT_SECRET = "replace-with-a-random-secret-at-least-32-bytes"
$env:AUTH_EXPOSE_DEV_CODE = "false"
$env:APP_CORS_ORIGINS = "https://your-domain.com"
$env:DASHSCOPE_API_KEY = "sk-your-key"  # 可选
```

## 4. 本地启动

后端：

```bash
cd backend
mvn spring-boot:run
```

前端：

```bash
cd frontend
npm ci
npm run dev
```

- 前端：`http://localhost:3000`
- 寻味智境：`http://localhost:3000/discover`
- 后端健康检查：`http://localhost:8088/actuator/health`
- 指标：`http://localhost:8088/actuator/prometheus`

本地开发时验证码会显示并自动填入。管理员演示手机号 `13800138000`，普通用户 `13800138002`。

## 5. 生产构建

```bash
cd backend
mvn clean package
# target/heritage-food-backend-2.0.0.jar

cd ../frontend
npm ci
npm run build
npm test
# dist/
```

启动后端：

```bash
java -jar target/heritage-food-backend-2.0.0.jar
```

生产启动前应确认：

- 已替换数据库密码与 JWT 密钥。
- `AUTH_EXPOSE_DEV_CODE=false`，并已接入真实短信发送服务。
- CORS 仅包含正式前端来源，管理账号来自服务端角色。
- 不公开上传目录中的敏感文件，限制上传类型和大小。
- 按需限制 Actuator 的网络暴露范围，并配置 Prometheus 采集权限。
- 旧 v1 用户域写接口完成资源归属改造后再对外开放完整业务。

## 6. Nginx 参考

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

    location ~ ^/(file|uploads|images)/ {
        proxy_pass http://127.0.0.1:8088;
    }
}
```

正式域名应启用 HTTPS；上述 `listen 80` 仅展示路由结构。

## 7. 健康检查与故障定位

| 现象 | 检查 |
|---|---|
| 启动报数据库连接失败 | MySQL 是否启动、库是否导入、账号权限和环境变量 |
| 页面空白/刷新 404 | Nginx `try_files` history 回退 |
| 登录提示验证码错误 | 是否超过 5 分钟、60 秒冷却或 5 次错误上限 |
| 刷新令牌返回 401 | 令牌是否已旋转、撤销或过期；客户端是否错误重放旧值 |
| 管理接口 401/403 | 401 检查 Bearer，403 检查用户启用角色 |
| 回答显示检索归纳 | 未配置模型 Key；这是设计的可离线降级，不是故障 |
| 模型异常后降级 | 检查 DashScope Key、模型权限、网络与超时；来源检索仍可使用 |
| CSV 中文乱码 | 使用带 BOM 的 v2 导出，不要用旧空字节导出接口 |
| 图片 404 | 前端 `public/images` 与后端 `uploads/` 是否存在且可访问 |

日志和错误响应都带 traceId，可用于关联同一次请求。生产日志中不要记录 JWT、验证码、API Key 或数据库密码。
