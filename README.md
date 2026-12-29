# xiaole-workbench 个人效率工作台

把日常使用的多个效率看板整合到同一个工程里，按日逐步新增模块（当前 **2/18**）。这是个人效率工作台演示项目，不是生产系统，不含登录鉴权与多租户；本地 docker-compose 一键起（MySQL 8 + 后端 + 前端），为空密码演示配置，请勿直接暴露到公网，公网演示部署见下方「在线演示」与 deploy/（只读、独立强密码）。

前端应用壳提供菜单/tab 切换模块，路由形如 `#/executive`；后端采用 Maven 多模块，业务表按模块前缀分表（一库分表），便于后续模块独立演进。

## 在线演示

https://workbench.0520888.xyz

演示数据、只读：增删改与 seed 接口在公网返回 403，界面里的增删改按钮不可用，属预期。部署形态为 NAS Docker（MySQL + 后端 + 前端 nginx），配置见 deploy/。

## 模块清单

| # | 模块 | 目录 | 状态 | 日期 |
| --- | --- | --- | --- | --- |
| 1 | 总裁看板 | `backend/module-executive`、`frontend/src/pages/executive` | 已上线 | 2026-12-28 |
| 2 | 抽奖看板 | `backend/module-lottery`、`frontend/src/pages/lottery` | 已上线 | 2026-12-29 |

后续规划中（仅列名称，尚未实现，无页面与接口）：好价雷达、任务甘特、日程待办、资料速查。新增模块时在 `frontend/src/modules.ts` 注册页面，在 `backend/` 下新增 `module-*` 并由 `app` 聚合，SQL 表使用对应模块前缀。

## 技术栈

- 后端：Java 17、Spring Boot 3.5.6、Spring Data JPA / Hibernate 6.6、MySQL 8、Maven 多模块 REST
- 前端：React 19、TypeScript、Vite 7、Ant Design 6 / Ant Design X、Tailwind CSS 4、`@tanstack/react-query`
- 无 Redis（当前模块不需要，后续模块确有缓存需求时再加）、无登录、无第三方私有 SDK；依赖全部为 Maven / npm 公共版本

## 模块 #1：总裁看板

把 AI 助手与外包模型按楼层（1 楼求职 / 2 楼运营 / 3 楼董事长）摆成办公室工位，展示状态与当前任务。支持状态汇总、楼层筛选、巡视轮播、卡点清单、数字员工名册与增删改、重置演示名单。

### 截图（真实 MySQL + 后端 + 前端 REST 渲染）

桌面 1440×900：

![总裁看板桌面截图](docs/screenshots/executive-desktop.png)

移动 390×844：

![总裁看板移动截图](docs/screenshots/executive-mobile.png)

两张截图由无头浏览器访问本地前端、经 Vite 代理真实调用 Spring Boot `GET /api/employees` 后截取，展示 `db/seed.sql` 中的 15 名演示员工与三层楼。

### REST 接口

| 方法与路径 | 说明 | 返回 |
| --- | --- | --- |
| `GET /api/employees` | 查询全部员工，按楼层/排序号升序 | `{employees:[...]}` |
| `PUT /api/employees/{name}` | 更新 `status` / `task` / `duty` / `floor`（可选） | `{ok,message,employee}` |
| `POST /api/employees` | 新增员工（body 含 `name/floor/duty/status/task`） | `{ok,message,employee}` |
| `DELETE /api/employees/{name}` | 移除员工 | `{ok,message}` |
| `POST /api/employees/seed` | 仅空表时灌入 15 人演示数据，不覆盖 | `{seeded,total}` |

表 `executive_employees`：`id` / `name`(unique) / `floor` / `duty` / `status`(`working|pending|blocked|done`) / `task` / `sort_order` / `updated_at`。

## 模块 #2：抽奖看板

记录 X / 微博 / 其他官方抽奖的待参与、已参与、开奖与结果：支持列表筛选（平台、状态 Tab、搜索、排序、星标、待核对）、新增与编辑、快速状态标记、星标、删除，以及今日参与额度、开奖倒计时与中奖率统计。空表自动灌入 9 条虚构演示数据，开奖/截止/参与日期相对启动时间生成，五种状态与三个平台全覆盖。

### 截图（真实 MySQL + 后端 + 前端 REST 渲染）

桌面 1440×900：

![抽奖看板桌面截图](docs/screenshots/lottery-desktop.png)

移动 390×844：

![抽奖看板移动截图](docs/screenshots/lottery-mobile.png)

两张截图由无头 Chrome 访问本地前端 `#/lottery`、经 Vite 代理真实调用 Spring Boot `GET /api/lotteries` 后截取，展示 `lottery_entries` 中的 9 条演示抽奖与统计卡片。

### REST 接口

| 方法与路径 | 说明 | 返回 |
| --- | --- | --- |
| `GET /api/lotteries` | 查询全部抽奖，按 `updatedAt desc, id desc` | `{items:[...]}` |
| `POST /api/lotteries` | 新增抽奖（`title` 必填≤200；`platform` 默认 `weibo`、`status` 默认 `todo`；非 `todo/skipped` 时记 `enteredAt=now`） | `{item}` |
| `PUT /api/lotteries/{id}` | 全字段更新（不存在返回明确错误；`enteredAt` 规则同源） | `{item}` |
| `PATCH /api/lotteries/{id}/status` | 快速标记状态，可选 `resultNote`（`enteredAt` 规则同源） | `{item}` |
| `PATCH /api/lotteries/{id}/star` | 星标/取消星标（`starred` 布尔） | `{item}` |
| `DELETE /api/lotteries/{id}` | 删除一条记录 | `{ok:true}` |
| `POST /api/lotteries/seed` | 仅空表时灌入 9 条虚构演示数据，不覆盖 | `{seeded,total}` |

响应字段与移植源 `lotteryShape` 一致（camelCase）：`id` / `platform` / `organizer` / `title` / `prize` / `prizeValue` / `url` / `requirements` / `status` / `starred` / `drawAt` / `deadlineAt` / `enteredAt` / `resultNote` / `notes` / `createdAt` / `updatedAt`。表 `lottery_entries` 建表 SQL 位于 `backend/app/src/main/resources/db/schema.sql`。

## 本地运行

### 1. 启动 MySQL 8

使用 Docker：

```bash
docker compose up -d mysql
```

或使用本机已安装的 MySQL，创建空库：

```sql
CREATE DATABASE IF NOT EXISTS xiaole_workbench DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

后端启动时由 `spring.sql.init` 在 JPA 之前执行 `db/schema.sql` 建表，Hibernate 以 `ddl-auto: validate` 校验实体映射；若 `executive_employees` 为空则由 `EmployeeService` 执行 `db/seed.sql` 灌入 15 名演示员工（幂等，不覆盖已有数据），若 `lottery_entries` 为空则由 `LotteryService` 生成 9 条相对日期的演示抽奖（幂等，不覆盖已有数据）。

### 2. 启动后端

```bash
cd backend
mvn -q compile
mvn spring-boot:run
# 或 java -jar app/target/workbench-app-1.0.0.jar
```

默认监听 `18080`，唯一启动入口为 `com.xiaole.workbench.app.WorkbenchApplication`。可用环境变量覆盖：

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `18080` | 后端 HTTP 端口 |
| `DB_URL` | `jdbc:mysql://127.0.0.1:3306/xiaole_workbench?...` | JDBC 连接串 |
| `DB_USERNAME` | `root` | 数据库用户 |
| `DB_PASSWORD` | 空 | 数据库密码 |

例如本机 MySQL 使用 `3307` 端口时：

```bash
DB_URL='jdbc:mysql://127.0.0.1:3307/xiaole_workbench?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false' \
DB_USERNAME=root DB_PASSWORD='' SERVER_PORT=18090 mvn spring-boot:run
```

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev
```

Vite 默认监听 `5173`，将 `/api` 代理到 `http://127.0.0.1:18080`；后端端口不同时设置 `VITE_API_TARGET=http://127.0.0.1:18090`。生产构建：`npm run build`。

## 目录结构

```
.
├── backend/
│   ├── pom.xml                     Maven 父工程（模块管理 + dependencyManagement）
│   ├── common/                     公共层：ApiResponse、全局异常处理、BaseEntity、CORS
│   ├── module-executive/           总裁看板模块（com.xiaole.workbench.executive）
│   ├── module-lottery/             抽奖看板模块（com.xiaole.workbench.lottery）
│   └── app/                        唯一 Spring Boot 启动入口 + application.yml + db/{schema,seed}.sql
├── frontend/
│   ├── src/App.tsx                 应用壳与菜单路由
│   ├── src/modules.ts              模块注册表
│   ├── src/theme.css               共用主题
│   ├── src/pages/executive/        总裁看板页面与 REST 请求层
│   └── src/pages/lottery/          抽奖看板页面、REST 请求层与局部样式
├── docs/screenshots/               桌面与移动真实截图
└── docker-compose.yml              MySQL 8 一键启动
```

## 演示数据说明

`backend/app/src/main/resources/db/seed.sql` 中的 15 名员工与任务文案均为虚构演示数据，不含真实个人信息、账号或凭证。抽奖看板的 9 条演示抽奖由 `LotteryService` 在空表时生成，主办方为「示例品牌A/示例科技/示例生活」等虚构名称，链接均为 `https://example.com/...`，奖品为耳机、图书、咖啡券等通用奖品，日期相对启动时间偏移；同样不含真实品牌活动、链接、账号或姓名。替换成自己的数据时可直接编辑 seed / 演示数据生成逻辑，或通过界面/REST 增删改。

## 分支说明

`main` 为主分支。

## License

[MIT](LICENSE)
