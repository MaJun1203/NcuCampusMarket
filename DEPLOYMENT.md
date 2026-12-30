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
2. 已有 MySQL 8 数据库升级前请先备份并暂停写入。先运行 [订单升级脚本](database/upgrade_orders.sql) 的查询部分，核对重复的进行中订单和重复评价。解决冲突后再依次执行两条 ALTER，再继续执行下方尚未应用的升级。旧订单缺失的下单价保留为空。新库只运行 `database/init.sql`。

   防超卖可选设置环境变量 `MARKET_REDIS_URL=redis://127.0.0.1:6379`。同一市场的各实例使用相同 Redis 库，在事务结束时释放商品锁，超时时间为 10 秒。未配置或连接失败时仍使用数据库条件更新、事务和唯一索引防止重复下单。
3. 记录数据库连接地址、用户名和密码。
4. 首次部署后立即修改默认管理员密码。

生产环境不要直接使用 `root` 账号，建议创建只拥有 `campus_trade` 权限的独立用户。

### 预约面交升级

新库仅运行最新版 `database/init.sql`。已有库应先备份并停止旧版写入，按以下顺序补齐缺失的迁移，不要重复运行已经完成的 ALTER。

1. 未引入订单快照和进行中订单唯一索引的版本，先按上文运行 [订单升级脚本](database/upgrade_orders.sql)。
2. 如果尚未创建校园邮箱绑定表，运行 [校园邮箱升级脚本](database/upgrade_campus_email.sql)。
3. 若交易表尚无 `payment_deadline` 和 `reservation_deadline`，运行 [旧版超时字段脚本](database/upgrade_order_timeout.sql)，期间不要启动旧版应用。
4. 若已有 `payment_deadline`，运行 [预约升级脚本](database/upgrade_reservations.sql)。该脚本将截止字段重命名为 `reservation_deadline`，扩展进行中订单的唯一索引并同步商品状态。旧 PENDING 从迁移时起有 24 小时供卖家确认。旧 PAID 保持锁定，卖家核实后确认收款，买家再确认收货。已完成和已取消的记录保持原状态。
5. 旧库在暂停写入并备份后，先执行[联系方式升级脚本](database/upgrade_user_contacts.sql)中的两条查询。若返回用户 ID，先核对并处理重复账号，直到两条查询均无结果。再执行一次 UPDATE 和 ALTER，为手机号、联系邮箱分别创建唯一索引。空值统一为 NULL，邮箱去除首尾空格并转小写。校园邮箱绑定表保持独立。
5. 核对进行中订单对应的商品为 RESERVED，再同时发布新版前后端。

`RESERVATION_TIMEOUT_MINUTES` 默认 1440，须为正整数，重启后仅影响新预约。旧的 ORDER_PAYMENT_TIMEOUT_MINUTES 不再生效。时间以 Unix 秒保存。启动后立即扫描，此后每轮结束 10 秒再扫描，每批 100 笔。仅 PENDING 超时会取消并恢复在售。接受时同样校验截止时间。每笔预约独立提交，释放失败时回滚并在下轮重试。

导航栏约每 30 秒刷新待处理提醒，覆盖卖家待确认、面交到点及买家待收货。提醒仅在站内显示。管理员可查看订单，在商品管理或举报管理中下架违规商品。

### 校园认证部署

已有库升级时请先备份，执行一次 [校园邮箱绑定脚本](database/upgrade_campus_email.sql) 后再启动新版后端。新库已包含此表。旧账号保持未认证状态，原有联系邮箱不会自动绑定。

正式发信需要 Redis 和 SMTP。可以在 `backend/.env` 中加入下列属性，从项目根目录或 backend 目录启动后端，并在修改配置后重启。文件使用 Java properties 语法，不加引号，不要提交真实授权码。发件账号可使用平台自己的邮箱，收件地址必须属于 ncu.edu.cn 主域名。

```properties
MARKET_REDIS_URL=redis://127.0.0.1:6379
spring.mail.host=smtp.example.com
spring.mail.port=587
spring.mail.username=sender@example.com
spring.mail.password=替换为发件邮箱授权码
```

默认使用 STARTTLS。若服务商要求隐式 TLS，按服务商设置端口（通常为 465），并设置 `CAMPUS_MAIL_SSL=true` 和 `CAMPUS_MAIL_STARTTLS=false`。发件人默认使用登录用户名，必要时另设 `CAMPUS_MAIL_FROM`。也可使用进程环境变量 SPRING_MAIL_HOST、SPRING_MAIL_PORT、SPRING_MAIL_USERNAME 和 SPRING_MAIL_PASSWORD。

验证码仅用于本次账号与邮箱的匹配，5 分钟内有效，输错 5 次或验证成功即失效。账号和邮箱均需间隔 60 秒才可重发，24 小时内各最多 10 次，同一来源 IP 最多 100 次。反向代理部署时应确保服务端能识别真实客户端地址，并只信任受控代理。发信或 Redis 故障时无法完成新绑定，已绑定用户仍可交易。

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
