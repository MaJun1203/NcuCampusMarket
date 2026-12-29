# 部署说明

## 1. 部署范围

这是一个前后端分离项目：

- 前端：Vue 3 静态资源
- 后端：Spring Boot REST API
- 数据库：MySQL 8
- 文件：默认保存在后端本地 `uploads` 目录

GitHub Pages 只能托管前端静态文件，不能启动 Spring Boot 或连接 MySQL。因此，完整演示需要分别准备前端托管、后端服务和云数据库。

## 2. 数据库

1. 创建 MySQL 8 实例。
2. 已有 MySQL 8 数据库升级前请先备份并暂停写入。先运行 [订单升级脚本](database/upgrade_orders.sql) 的查询部分，核对重复的进行中订单和重复评价。解决冲突后再依次执行两条 ALTER，然后部署新版后端。旧订单缺失的下单价保留为空。新库只运行 `database/init.sql`。

   后端可选设置环境变量 `MARKET_REDIS_URL=redis://127.0.0.1:6379`。同一市场的各实例使用相同 Redis 库，在事务结束时释放商品锁，超时时间为 10 秒。未配置或连接失败时仍使用数据库条件更新、事务和唯一索引防止重复下单。
3. 记录数据库连接地址、用户名和密码。
4. 首次部署后立即修改默认管理员密码。

生产环境不要直接使用 `root` 账号，建议创建只拥有 `campus_trade` 权限的独立用户。

## 3. 后端环境变量

至少需要配置：

```text
DB_URL=jdbc:mysql://HOST:3306/campus_trade?useUnicode=true&characterEncoding=utf-8&serverTimezone=Asia/Shanghai
DB_USERNAME=YOUR_DB_USER
DB_PASSWORD=YOUR_DB_PASSWORD
JWT_SECRET=YOUR_RANDOM_SECRET
AI_API_KEY=YOUR_DEEPSEEK_KEY
FILE_UPLOAD_DIR=/data/campus-trade/uploads
CORS_ALLOWED_ORIGINS=https://YOUR_FRONTEND_DOMAIN
```

说明：

- `JWT_SECRET` 建议使用至少 64 字节的随机值，生成后固定保存。
- `AI_API_KEY` 可以留空，系统会使用本地规则兜底。
- 多个允许跨域的前端地址使用英文逗号分隔。
- 云平台临时磁盘不适合保存上传图片，正式环境应替换为对象存储。

## 4. 后端构建与启动

```bash
cd backend
mvn clean package -DskipTests
java -jar target/campus-trade-1.0.0.jar
```

也可以直接使用：

```bash
mvn spring-boot:run
```

## 5. 前端构建

```bash
cd frontend
npm ci
npm run build
```

构建结果位于 `frontend/dist`。将 `dist` 目录部署到 Vercel、Netlify、Cloudflare Pages 或 Nginx。

前端默认请求同域 `/api` 和 `/uploads`。如果前后端使用不同域名，需要在托管平台配置重写规则，将这两个路径转发到 Spring Boot 服务；否则需要同步调整前端 API 和图片地址。

## 6. 推荐部署拓扑

```text
用户浏览器
   │
   ├── 前端静态站点（Vercel / Netlify / Nginx）
   │       └── /api、/uploads 反向代理
   │
   └── Spring Boot 服务（Render / Railway / 云服务器）
           ├── MySQL 云数据库
           └── 对象存储（推荐）
```

## 7. 部署检查清单

- [ ] 数据库脚本已执行
- [ ] 后端环境变量已配置
- [ ] 已撤销曾出现在 Git 历史中的旧 AI Key 和数据库密码
- [ ] 默认管理员密码已修改
- [ ] `CORS_ALLOWED_ORIGINS` 只包含真实前端域名
- [ ] 上传目录可写且具备备份策略
- [ ] 前端 `/api` 和 `/uploads` 已正确代理
- [ ] 后端健康检查、日志和错误告警已开启
- [ ] GitHub Actions 构建通过
