# Ncu校集 · 校园二手交易平台

[![Vue 3](https://img.shields.io/badge/Vue-3-42b883?logo=vuedotjs&logoColor=white)](https://vuejs.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2-6db33f?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-4479a1?logo=mysql&logoColor=white)](https://www.mysql.com/)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

一个面向校园场景的前后端分离二手交易平台。系统覆盖商品发布与检索、收藏留言、买卖沟通、交易状态、信用评价、举报处理和后台管理，并提供可选的 DeepSeek 文本生成和规则引擎兜底能力。

> AI 能力说明：项目已接入可选的 DeepSeek Chat Completions API，用于标题与描述生成、智能客服等场景；未配置 API Key 或远端服务不可用时，会切换到本地规则引擎，保证核心功能仍可使用。

## 闲鱼在售比价

在 AI 助手、商品详情和发布编辑页获取估价后，点击「查询在售价」可查看闲鱼同款搜索结果、在售均价、中位数与校内报价对比。后端可选配置 DataXAPI。默认每天最多发起 10 次外部查询，演示版只展示模拟数据。详见[估价与额度配置](PRICING.md)。

## 校园邮箱绑定

手机号与联系邮箱各自唯一，联系邮箱可留空，大小写视为相同。旧库请按[部署说明](DEPLOYMENT.md)升级唯一索引。

手机号注册、登录、浏览、收藏、私聊和估价无需校园认证。首次发布、重新上架或购买时验证并绑定 `@ncu.edu.cn` 邮箱。同一账号只需成功绑定一次。校园邮箱标识表示用户曾验证邮箱使用权，不保证当前学籍。个人中心的联系邮箱与认证独立。

已有数据库需先执行 [邮箱升级脚本](database/upgrade_campus_email.sql)。正式环境发送验证码需要 Redis 和 SMTP，详见[部署说明](DEPLOYMENT.md)。演示环境使用本地模拟验证码。

## 预约面交

买家在商品详情提交预约后，商品显示为「已预约」。双方可在「我的交易 → 查看详情」联系对方。卖家默认有 24 小时接受或拒绝。拒绝、取消或未及时接受都会释放商品。接受时，卖家填写双方约定的面交时间、校区和地点。超过面交时间仅提醒，双方可在确认收款前取消。

平台不代收款。双方当面验货、线下结算后，卖家核实到账并确认收款，买家拿到商品后确认收货，商品才标记为已售并开放评价。确认收款后无法取消。违规商品可在详情页举报。管理员可直接下架，也可在举报管理中确认违规并下架。卖家不能自行恢复违规商品，解除下架后仍需卖家手动上架。已有预约可正常结束，取消或超时不会恢复违规商品。

已有数据库需要执行 [预约升级脚本](database/upgrade_reservations.sql)，请先核对[部署顺序](DEPLOYMENT.md)。

## 订单升级与 Redis

已有 MySQL 8 数据库升级前请先备份并暂停写入。先运行 [订单升级脚本](database/upgrade_orders.sql) 的查询部分，核对重复的进行中订单和重复评价。解决冲突后再依次执行两条 ALTER，再按部署说明执行其余缺失的升级。旧订单缺失的下单价保留为空。新库只运行 `database/init.sql`。

交易防超卖可选设置环境变量 `MARKET_REDIS_URL=redis://127.0.0.1:6379`。同一市场的各实例使用相同 Redis 库，在事务结束时释放商品锁，超时时间为 10 秒。未配置或连接失败时仍使用数据库条件更新、事务和唯一索引防止重复下单。

## 纯前端演示

```bash
cd frontend
npm ci
npm run demo
```

打开 [Ncu校集](http://localhost:3001)，可直接浏览商品。登录页支持一键体验普通用户和管理员。演示数据保存在浏览器本地，详见 [演示说明](frontend/DEMO.md)。

## 功能概览

- **用户与权限**：手机号注册、JWT 登录鉴权、用户资料、管理员角色控制
- **商品市场**：商品发布、图片上传、分类筛选、关键词搜索、价格排序、上下架
- **互动功能**：收藏、商品留言与回复、买卖双方站内对话、未读消息统计
- **交易流程**：创建交易、更新交易状态、查看买卖双方交易详情
- **信用评价**：买家在交易完成后评分，展示卖家综合评分和历史成交
- **平台治理**：商品举报、管理员审核、用户/商品/分类/交易管理
- **智能辅助**：标题与描述生成、智能客服、价格建议、商品风险检测

## 技术栈

| 层级 | 技术 |
|---|---|
| 前端 | Vue 3、Vite、Vue Router、Pinia、Axios、Element Plus |
| 后端 | Java 17、Spring Boot 3.2、Spring Security、JWT、MyBatis-Plus |
| 数据库 | MySQL 8.0 |
| AI | DeepSeek Chat Completions API，失败或未配置时使用本地规则引擎 |
| 工程化 | Maven、npm、GitHub Actions |

## 系统架构

```text
Browser
  │
  ├── Vue 3 / Element Plus
  │       └── Axios + JWT
  │
  └── Spring Boot REST API
          ├── Spring Security + JWT
          ├── Controller / Service
          ├── MyBatis-Plus
          ├── MySQL
          ├── Local image storage
          └── DeepSeek API (optional)
```

## 项目结构

```text
NcuCampusMarket/
├── backend/                 # Spring Boot 后端
│   ├── src/main/java/       # Controller、Service、Mapper、Entity、DTO/VO
│   ├── src/main/resources/  # application.yml、初始化 SQL
│   └── pom.xml
├── frontend/                # Vue 3 前端
│   ├── src/api/             # REST API 封装
│   ├── src/views/           # 业务页面与后台页面
│   ├── src/router/          # 路由与登录守卫
│   └── package.json
├── database/                # 数据库初始化和建表脚本
├── docs/er图.png            # 数据库 ER 图
├── .github/workflows/ci.yml # 前后端自动构建
├── .env.example             # 环境变量模板（不含真实值）
└── DEPLOYMENT.md            # 本地与云端部署说明
```

## 数据库设计

![数据库 ER 图](docs/er图.png)

## 本地运行

### 1. 环境要求

| 软件 | 要求 |
|---|---|
| JDK | 17+ |
| Maven | 3.6+ |
| Node.js | 18+ |
| MySQL | 8.0+ |

### 2. 初始化数据库

```bash
mysql -u root -p < database/init.sql
```

默认数据库名为 `campus_trade`。

### 3. 配置后端环境变量

后端不再在仓库中保存数据库密码、JWT 密钥或 AI API Key。请参考 [.env.example](.env.example)，在 PowerShell 中为当前终端设置变量：

```powershell
$env:DB_URL="jdbc:mysql://localhost:3306/campus_trade?useUnicode=true&characterEncoding=utf-8&serverTimezone=Asia/Shanghai"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="你的数据库密码"
$env:JWT_SECRET="至少32字节的随机字符串"
$env:AI_API_KEY=""
$env:FILE_UPLOAD_DIR="./uploads"
$env:CORS_ALLOWED_ORIGINS="http://localhost:3000"
```

生成 JWT 随机密钥：

```powershell
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$bytes = New-Object byte[] 64
$rng.GetBytes($bytes)
[Convert]::ToBase64String($bytes)
```

### 4. 启动后端

```bash
cd backend
mvn spring-boot:run
```

后端地址：`http://localhost:8080`

### 5. 启动前端

```bash
cd frontend
npm ci
npm run dev
```

前端地址：`http://localhost:3000`

### 6. 本地演示账号

| 角色 | 账号 | 密码 |
|---|---|---|
| 管理员 | `admin` | `admin123` |
| 普通用户 | 注册创建 | 自定 |

该账号仅用于本地演示。公开部署前请登录管理员账号并立即修改默认密码。

## AI 能力说明

- 配置 `AI_API_KEY` 后，标题生成、描述优化和智能客服会调用 DeepSeek。
- 未配置密钥或远端调用失败时，系统会回退到本地规则逻辑，核心页面仍可使用。
- 价格建议采用原价、成色和分类系数计算；风险检测采用敏感词和价格异常规则，不依赖外部模型。
- AI 接口要求登录，避免匿名请求消耗 API 配额。

## 安全设计

- 数据库、JWT 和 AI 凭据通过环境变量注入，不进入版本库。
- Spring Security 对商品写入、留言、AI、举报和后台接口进行身份校验。
- 后台接口要求 `ADMIN` 角色；聊天、交易详情和评价操作会校验数据归属。
- 图片上传限制为 `jpg/jpeg/png/webp`，单张不超过 5MB。
- CORS 来源通过 `CORS_ALLOWED_ORIGINS` 显式配置。

> 如果曾将真实密钥提交到 Git，仅删除当前文件并不安全；必须在对应平台撤销/轮换密钥。

## 已知限制

- 站内消息目前通过页面请求和未读轮询更新，不是 WebSocket 实时推送。
- 图片默认保存在后端本地目录，生产环境建议接入对象存储。
- 交易流程记录线下成交状态，不包含真实支付或资金托管。
- 当前未包含消息队列和容器化部署配置。

## 部署

GitHub 可以托管代码与展示 README，但 GitHub Pages 不能直接运行 Spring Boot 和 MySQL。完整演示需要分别部署前端、后端和数据库，具体步骤见 [DEPLOYMENT.md](DEPLOYMENT.md)。

## 持续集成

GitHub Actions 会在推送和提交 Pull Request 时执行：

- 后端：`mvn -B -f backend/pom.xml test`
- 前端：`npm ci && npm run build`

## License

本项目使用 [MIT License](LICENSE)。
