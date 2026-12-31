# Ncu 校集本地演示库

[演示脚本](campus_trade_demo.sql) 包含 MySQL 8 建库、建表和模拟数据。所有账号、聊天、成交价和评价均为虚构数据，仅供本地演示。不要在生产环境导入或连接真实发信服务。

## 导入与启动

在仓库根目录执行以下命令。请使用有建库权限的本地 MySQL 账号，先确认 `campus_trade_demo` 不存在。如果库名冲突，请停止导入，不要使用 `--force`。无需再运行 `init.sql`。

```sh
mysql --default-character-set=utf8mb4 -u root -p < database/demo/campus_trade_demo.sql
mkdir -p backend/uploads/ncu-demo
cp frontend/src/mock/catalog/*.jpg backend/uploads/ncu-demo/
```

脚本使用导入时的数据库时间计算预约期限。16 张本地图片按品类复用，若已配置 `FILE_UPLOAD_DIR`，将图片复制到该目录下的 `ncu-demo` 文件夹。

从 `backend` 目录启动后端时，将 `DB_URL` 指向演示库，并沿用本机数据库凭据。示例连接地址如下。

```text
jdbc:mysql://localhost:3306/campus_trade_demo?useUnicode=true&characterEncoding=utf-8&serverTimezone=Asia/Shanghai
```

在 `frontend` 目录运行 `npm run dev` 连接后端。`npm run demo` 使用独立的浏览器模拟数据。

## 演示账号

| 身份 | 账号 | 密码 |
| --- | --- | --- |
| 买家 | 13800000001 | demo123 |
| 卖家 | 13800000002 | demo123 |
| 未认证用户 | 13800000003 | demo123 |
| 多次成交的卖家 | 13800000004 | demo123 |
| 管理员 | admin | admin123 |

买卖双方可查看待确认、待面交、待收货的预约。估价时输入「头戴式蓝牙降噪耳机」，选择「电子产品」和「几乎全新」，可查看 15 笔模拟成交样本。
