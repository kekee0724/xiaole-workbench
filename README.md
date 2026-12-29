# xiaole-workbench 个人效率工作台

把日常使用的多个效率看板整合到同一个工程里。当前 **原 18 面板已开源 2 个 + 额外新增知识库 RAG 模块**：知识库 RAG 为面试需求额外新增，不在原 18 面板顺序表内，也不占每日一个模块名额（明日向量看板照常）。这是个人效率工作台演示项目，不是生产系统，不含登录鉴权与多租户；本地 docker-compose 一键起（MySQL 8 + 后端 + 前端），为空密码演示配置，请勿直接暴露到公网，公网演示部署见下方「在线演示」与 deploy/（只读、独立强密码）。

前端应用壳提供菜单/tab 切换模块，路由形如 `#/executive`；后端采用 Maven 多模块，业务表按模块前缀分表（一库分表），便于后续模块独立演进。

## 在线演示

https://workbench.0520888.xyz

演示数据、只读：增删改与 seed 接口在公网返回 403，界面里的增删改按钮不可用，属预期。部署形态为 NAS Docker（MySQL + 后端 + 前端 nginx），配置见 deploy/。

## 模块清单

| # | 模块 | 目录 | 状态 | 日期 |
| --- | --- | --- | --- | --- |
| 1 | 总裁看板 | `backend/module-executive`、`frontend/src/pages/executive` | 已上线 | 2026-12-28 |
| 2 | 抽奖看板 | `backend/module-lottery`、`frontend/src/pages/lottery` | 已上线 | 2026-12-29 |
| 额外 | 知识库 RAG | `backend/module-knowledge`、`frontend/src/pages/knowledge` | 已上线 | 2026-12-29 |

计数口径：原 18 面板按顺序已开源 **2/18**（总裁看板、抽奖看板）；上表第 3 行「知识库 RAG」为额外新增模块，不在原 18 面板顺序表内、不占每日一个模块名额。后续规划中（仅列名称，尚未实现，无页面与接口）：好价雷达、任务甘特、日程待办、资料速查、向量看板。新增模块时在 `frontend/src/modules.ts` 注册页面，在 `backend/` 下新增 `module-*` 并由 `app` 聚合，SQL 表使用对应模块前缀。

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

## 重点模块：知识库 RAG 与 100MB 大 PDF 处理（额外新增，不占每日名额）

本模块为面试需求**额外新增**，不属于原 18 面板顺序表，也不占每日一个模块名额。后端位于 `backend/module-knowledge`（包 `com.xiaole.workbench.knowledge`），前端位于 `frontend/src/pages/knowledge`，菜单项「知识库 RAG」在 `frontend/src/modules.ts` 注册。三张业务表 `knowledge_documents` / `knowledge_chunks` / `ingestion_jobs` 与既有模块一库分表，完全不改动总裁看板与抽奖看板功能。

### 面试官视角：5 个核心亮点

1. **100MB / 1180 页大 PDF 流式入库**：单页缓冲上限 256KB，逐页解析不整文件进内存；文本层质量门（覆盖率 < 85% 或乱码率 > 5%）自动触发 OCR 兜底，演示手册共 47 页走 OCR，完整入库 7 分 42 秒。
2. **父子 chunk + 双 hash 幂等**：父块保留章节上下文（不参与检索），子块 500–800 token、12% 重叠参与检索并通过 `parentChunkId` 回溯；文件级 `file_hash` 唯一约束 + chunk 级 `(document_id, content_hash)` 唯一约束，重复文件直接拦截并留痕。
3. **权限前置过滤 + 混合检索引用溯源**：`access_scope` 在数据库层检索前过滤（pre-filter），不存在「先检索后过滤」的越权召回；BM25 近似关键词分（0.55）+ 向量余弦分（0.45）+ rerank 精排，结果附文档名与页码引用防幻觉。
4. **可观测异步状态机与断点续跑**：`PENDING → PARSING → CHUNKING → EMBEDDING → INDEXED / FAILED`，带进度 %、`processed_pages` 分片断点与阶段 trace；失败任务支持从断点页重试，重复文件拦截不可重试。
5. **闭环评测与生产演进路径**：内置 8 条虚构评测集，真实调用混合检索 top5 计算 micro-Recall@5 = **0.875**（14/16）；演示版 MySQL JSON + 应用层余弦，生产优先 **pgvector**（同库事务一致），千万级备选 Milvus，并明确演示版边界。

### 100MB PDF 入库流水线（全流程）

| 阶段 | 处理动作 | 关键参数 / 产物 |
| --- | --- | --- |
| 0. 登记 | `POST /api/knowledge/documents`，计算 `SHA-256(file_hash)`，命中已有文档则写 FAILED + `DUPLICATE_FILE_REJECTED` 拦截任务 | 文件级幂等；未命中创建 `PENDING` 任务 |
| 1. `PARSING` | 流式逐页读取（单页缓冲 ≤ 256KB），逐页评估文本层质量门 | 覆盖率 ≥ 85% 且乱码率 ≤ 5% 直接解析；否则 OCR 兜底 |
| 2. `CHUNKING` | 按标题层级 + 页码切父子块；表格/图片单独标注 `content_type`；计算每块 `SHA-256(content_hash)` | 父块约 1800 token 保上下文；子块 500–800 token、重叠 12%；`(document_id, content_hash)` 去重 |
| 3. `EMBEDDING` | 批量向量化，按固定窗口限流；演示版 128 维确定性向量存 MySQL JSON 列 | 32 条/批，60 批/分钟；生产替换为 embedding 服务 + pgvector |
| 4. `INDEXED` | 统计父子 chunk 数、OCR 页数、入库耗时，写完整 `stage_trace` | 100MB 手册：1180 页 / 3200 chunk（320 父 + 2880 子）/ 47 OCR 页 / 462 秒 |
| 5. 异常 `FAILED` | 记录失败页与原因，保留 `processed_pages` 断点 | 单页重试或断点续跑（`POST /api/knowledge/jobs/{id}/retry`） |
| 6. 检索 / 问答 | 权限前置过滤 → 关键词+向量混合打分 → rerank → 带引用输出 | 仅 `INDEXED` 文档的子块参与打分 |

### 架构图

```mermaid
flowchart TD
    A[文档登记 POST /api/knowledge/documents] --> B{file_hash 已存在?}
    B -- 是 --> B1[写 DUPLICATE_FILE_REJECTED 拦截任务<br/>文件级幂等，不重复解析]
    B -- 否 --> C[PENDING 异步任务入队]
    C --> D[PARSING 流式逐页解析<br/>单页缓冲 <=256KB]
    D --> E{文本层质量门<br/>覆盖率<85% 或 乱码率>5%?}
    E -- 是 --> F[OCR 兜底识别该页]
    E -- 否 --> G[直接抽取文本层]
    F --> H[CHUNKING 标题层级+页码父子分块<br/>子块 500-800 token / 12% 重叠]
    G --> H
    H --> I[content_hash 去重 + table/figure 标注]
    I --> J[EMBEDDING 32/批, 60 批/分钟限流]
    J --> K[(演示: MySQL JSON 向量<br/>生产: pgvector / Milvus)]
    K --> L[INDEXED 100% + stage_trace]
    L --> M[检索请求 query + scope]
    M --> N[权限前置过滤 pre-filter<br/>SQL 层按 access_scope 筛文档]
    N --> O[BM25 近似关键词分 + 余弦向量分]
    O --> P[rerank 精排 + 引用溯源<br/>文档名 + 页码 + parentChunkId]
    P --> Q[混合检索结果 / 带引用问答]
    H -. 失败页断点 processed_pages .-> R[FAILED 可单页重试]
```

### 关键设计（逐条对应大 PDF 与可靠性要求）

1. **流式解析，不整文件进内存**：`LargePdfPipeline.streamPages()` 按页边界流式消费 `InputStream`，单页缓冲上限 256KB；生产版替换为 PDFBox `PDFParser + RandomAccessRead` 逐页读取即可，内存占用与页数无关。
2. **文本层质量门 OCR 兜底**：每页计算有效字符覆盖率与乱码率（替换符 `U+FFFD`、控制字符、异常符号），**覆盖率 < 85% 或乱码率 > 5%** 即触发 OCR 兜底；演示手册 1180 页中 47 页触发 OCR，失败文档「旧版驱动兼容清单」在第 17 页覆盖率 0.31 / 乱码率 0.44 触发 OCR 超时并保留 `processed_pages=15` 断点。
3. **父子 chunk**：父块（`chunk_level=parent`）承载章节上下文，不进入检索打分；子块（`chunk_level=child`，`parent_chunk_id` 指向父块）按 500–800 token、12% 重叠切分，命中后通过 `parentChunkId` 回溯父块语义并输出引用。演示手册共 320 父 + 2880 子 = 3200 条。
4. **表格/图片单独标注**：`content_type` 区分 `text` / `table` / `figure`，含 `|` 或「参数表」的片段标为 `table`，避免表格数值在切块时被拆断；rerank 对表格数值类问题额外加权。
5. **文件 + chunk 双层 hash 幂等**：`knowledge_documents.file_hash` 唯一索引拦截重复文件（并记录 `DUPLICATE_FILE_REJECTED` 任务）；`knowledge_chunks(document_id, content_hash)` 唯一索引防止同一内容重复入库。`POST /api/knowledge/seed` 重复调用返回 `seeded=false, idempotent=true`，不重复造数据。
6. **断点续跑与失败单页重试**：`ingestion_jobs` 记录 `processed_pages`、`attempt_no`、`stage_trace`（每阶段进度/页数/时间/备注）；失败任务可从断点页继续，重复文件拦截记录禁止重试。
7. **embedding 批量调用限流**：默认 32 条/批、60 批/分钟固定窗口节拍；生产接真实 embedding 服务时按同一参数做令牌桶限流与失败退避。
8. **权限前置过滤（pre-filter）**：`KnowledgeChunkRepository.findPermissionFilteredChildChunks()` 通过 `JOIN KnowledgeDocument ON ... WHERE d.accessScope IN :scopes AND d.status = 'INDEXED'` 在数据库层先过滤，**先过滤再打分**，被排除文档不进入候选集与排序；响应中返回 `permissionFilter` 证明允许/排除文档数（`public` 检索排除 2 个受限/内部文档）。
9. **混合检索 + rerank + 引用溯源**：关键词分采用 BM25 近似（IDF 加权命中覆盖率 × 词频饱和），向量分采用归一化余弦相似度，权重 0.55 / 0.45；rerank 对精确短语命中、表格数值、步骤词加权；每条结果返回 `keywordScore / vectorScore / hybridScore / rerankScore` 与 `citation`（文档名 + `P.start-P.end` + chunk id + parent id）。问答演示基于检索片段抽取证据句并附 `[1][2][3]` 引用，不调真实大模型；生产版接 LLM 时以检索片段作为唯一上下文约束输出，防止幻觉。
10. **向量库生产优先 pgvector**：演示版在 MySQL 8 JSON 列存 128 维向量并在应用层计算余弦，**上限约 1 万条 chunk、百毫秒级检索延迟**，超出须切换生产方案；生产优先 `pgvector`（与业务库同库、事务一致、HNSW 索引，同时可保留 pre-filter 的 SQL 权限条件），千万级以上 chunk 再选 Milvus 独立向量集群。

### Recall@5 评测集

`GET /api/knowledge/evaluation` 返回 8 条虚构评测样例（事实查询 2 / 步骤操作 2 / 表格数值 2 / 跨页综合 2），ground truth 按目标页码区间与语义锚点动态标注，真实调用混合检索 top5 计算交集，micro-Recall@5 = **0.875**（14/16）。评测集与指标同时可在前端「大 PDF 处理与评测」Tab 查看，数值并非人工写死。

### 演示数据说明

`seed` 全部为虚构示例（产品型号「星桥智控 X200 工业网关」，不含真实姓名、联系方式、账号、公司 HR 或凭证）：6 份文档、3542 条父子 chunk、7 条任务记录，含 1 条重复文件拦截记录、1 条 `EMBEDDING 86%` 处理中任务、1 条 `FAILED 42%` 可断点重试任务；100MB 产品手册记录为 100.0 MB / 1180 页 / 3200 chunk / 462 秒 / 47 页 OCR。问答演示预置 4 类样例：事实查询（工作温度范围）、步骤操作（首次安装四步）、表格数值（额定功耗 12W / 峰值 18W / 2×千兆 / 2×RS-485）、跨页综合（无法联网 + 红灯闪烁排查）。

### 截图（真实 MySQL + 后端 + 前端 REST 渲染）

桌面 1440×900：

![知识库桌面截图](docs/screenshots/knowledge-desktop.png)

移动 390×844：

![知识库移动截图](docs/screenshots/knowledge-mobile.png)

两张截图由无头 Chrome 访问本地前端 `#/knowledge`、经 Vite 代理真实调用 Spring Boot `/api/knowledge/*`（连隔离 MySQL 演示库）后截取，可见 100MB 产品手册记录、入库任务状态机与进度、带页码的检索/问答引用。

### REST 接口表

统一返回 `common.ApiResponse` 结构 `{ok, message, data}`。

| 方法与路径 | 说明 | `data` 关键字段 |
| --- | --- | --- |
| `GET /api/knowledge/documents` | 文档列表，可选 `status` / `scope` 筛选 | `{items, total}` |
| `GET /api/knowledge/documents/{id}` | 文档详情（含任务、重复拦截记录、chunk 样例） | `{document, jobs, duplicateRejections, sampleChunks}` |
| `POST /api/knowledge/documents` | 文档登记 + 文件 hash 去重 + 异步入库任务 | `{document, job, deduplicated, message}` |
| `GET /api/knowledge/jobs` | 入库任务列表，可选 `documentId` / `stage` 筛选 | `{items, total}`（含进度与 `stageTrace`） |
| `POST /api/knowledge/jobs/{id}/retry` | 失败任务断点续跑重试 | `{job, message}` |
| `GET /api/knowledge/chunks` | chunk 列表，可选 `documentId` / `level` / `page` / `limit` | `{items, total, parentCount, childCount}` |
| `POST /api/knowledge/search` | 混合检索（`query` / `scope` / `topK`），结果带引用页码 | `{hits, totalCandidates, permissionFilter, latencyMs}` |
| `POST /api/knowledge/qa` | 带引用问答演示（`question` / `scope`，四类样例） | `{answer, category, citations, permissionFilter}` |
| `POST /api/knowledge/seed` | 幂等 seed，重复调用不重复造数据 | `{seeded, idempotent, insertedChunks, totalChunks, ...}` |
| `GET /api/knowledge/evaluation` | Recall@5 评测集与真实计算指标 | `{recallAt5, evaluatedQueries, samples}` |
| `GET /api/knowledge/overview` | 页面总览统计、旗舰文档、任务与权限过滤摘要 | `{documentCount, chunkCount, parentChunkCount, childChunkCount, recallAt5, ...}` |
| `GET /api/knowledge/pipeline` | 大 PDF 流水线阈值与向量库参数 | `{textLayerCoverageThreshold, garbledRateThreshold, ...}` |

核心表：`knowledge_documents`（`file_hash` 唯一、`access_scope`、`text_layer_coverage`、`garbled_rate`、`ocr_pages`）、`knowledge_chunks`（`parent_chunk_id`、`chunk_level`、`page_start/end`、`token_count`、`content_hash` 联合唯一、`embedding_json`）、`ingestion_jobs`（`stage`、`progress_percent`、`processed_pages`、`stage_trace` JSON）。建表 SQL 位于 `backend/app/src/main/resources/db/schema.sql`。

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

后端启动时由 `spring.sql.init` 在 JPA 之前执行 `db/schema.sql` 建表，Hibernate 以 `ddl-auto: validate` 校验实体映射；若 `executive_employees` 为空则由 `EmployeeService` 执行 `db/seed.sql` 灌入 15 名演示员工（幂等，不覆盖已有数据），若 `lottery_entries` 为空则由 `LotteryService` 生成 9 条相对日期的演示抽奖（幂等，不覆盖已有数据），若 `knowledge_documents` 为空则由 `KnowledgeSeedService` 灌入 6 份虚构文档 / 3542 条父子 chunk / 7 条任务（幂等；`POST /api/knowledge/seed` 重复调用不重复造数据）。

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
│   ├── module-knowledge/           知识库 RAG 模块（com.xiaole.workbench.knowledge）
│   └── app/                        唯一 Spring Boot 启动入口 + application.yml + db/{schema,seed}.sql
├── frontend/
│   ├── src/App.tsx                 应用壳与菜单路由
│   ├── src/modules.ts              模块注册表
│   ├── src/theme.css               共用主题
│   ├── src/pages/executive/        总裁看板页面与 REST 请求层
│   ├── src/pages/lottery/          抽奖看板页面、REST 请求层与局部样式
│   └── src/pages/knowledge/        知识库 RAG 页面、REST 请求层与局部样式
├── docs/screenshots/               桌面与移动真实截图
└── docker-compose.yml              MySQL 8 一键启动
```

## 演示数据说明

`backend/app/src/main/resources/db/seed.sql` 中的 15 名员工与任务文案均为虚构演示数据，不含真实个人信息、账号或凭证。抽奖看板的 9 条演示抽奖由 `LotteryService` 在空表时生成，主办方为「示例品牌A/示例科技/示例生活」等虚构名称，链接均为 `https://example.com/...`，奖品为耳机、图书、咖啡券等通用奖品，日期相对启动时间偏移；同样不含真实品牌活动、链接、账号或姓名。知识库 RAG 的 6 份文档、3542 条 chunk、7 条任务与 8 条评测样例由 `KnowledgeSeedService` 生成，产品型号「星桥智控 X200 工业网关」及安装/维护/规格参数全部虚构，不含真实姓名、手机号、邮箱、token 或公司信息。替换成自己的数据时可直接编辑 seed / 演示数据生成逻辑，或通过界面/REST 增删改。

## 分支说明

`main` 为主分支。

## License

[MIT](LICENSE)
