# xiaole-workbench 个人效率工作台

把日常使用的多个效率看板整合到同一个工程里。当前 **原 18 面板已开源 6 个 + 额外新增知识库 RAG、规则流程两个模块**：两个额外模块均不在原 18 面板顺序表内，也不占每日一个模块名额（原 18 模块顺序表与进度口径不变）。这是个人效率工作台演示项目，不是生产系统，不含正式登录鉴权与多租户（微信看板仅有 VIEWER/ADMIN 演示角色头，见模块 #6）；本地 docker-compose 一键起（MySQL 8 + 后端 + 前端），为空密码演示配置，请勿直接暴露到公网，公网演示部署见下方「在线演示」与 deploy/（只读、独立强密码）。

前端应用壳提供菜单/tab 切换模块，路由形如 `#/executive`；后端采用 Maven 多模块，业务表按模块前缀分表（一库分表），便于后续模块独立演进。

## 在线演示

https://workbench.0520888.xyz

演示数据、只读：增删改与 seed 接口在公网返回 403，界面里的增删改按钮不可用，属预期。部署形态为 NAS Docker（MySQL + 后端 + 前端 nginx），配置见 deploy/。

## 模块清单

| # | 模块 | 目录 | 状态 | 日期 |
| --- | --- | --- | --- | --- |
| 1 | 总裁看板 | `backend/module-executive`、`frontend/src/pages/executive` | 已上线 | 2026-12-28 |
| 2 | 抽奖看板 | `backend/module-lottery`、`frontend/src/pages/lottery` | 已上线 | 2026-12-29 |
| 3 | 向量看板 | `backend/module-vector`、`frontend/src/pages/vector` | 已上线 | 2026-12-30 |
| 4 | 外包看板 | `backend/module-outsourcing`、`frontend/src/pages/outsourcing` | 已上线 | 2026-12-31 |
| 5 | 智能代理 | `backend/module-agent`、`frontend/src/pages/agent` | 已上线 | 2027-01-01 |
| 6 | 微信看板 | `backend/module-messaging-monitor`、`frontend/src/pages/messaging-monitor` | 已上线（脱敏演示版） | 2027-01-02 |
| 额外 | 知识库 RAG | `backend/module-knowledge`、`frontend/src/pages/knowledge` | 已上线 | 2026-12-29 |
| 额外 | 规则流程 | `backend/module-ruleflow`、`frontend/src/pages/ruleflow` | 已上线 | 2026-12-29 |

计数口径：原 18 面板按顺序已开源 **6/18**（总裁看板、抽奖看板、向量看板、外包看板、智能代理、微信看板）；上表「知识库 RAG」「规则流程」两行为额外新增模块，不在原 18 面板顺序表内、不占每日一个模块名额，单独列示。后续规划中（仅列名称，尚未实现，无页面与接口）：好价雷达、任务甘特、日程待办、资料速查。新增模块时在 `frontend/src/modules.ts` 注册页面，在 `backend/` 下新增 `module-*` 并由 `app` 聚合，SQL 表使用对应模块前缀。

## 技术栈

- 后端：Java 17（实验版 Agent 在 JDK 17 上需 17.0.19+，也可用更新 JDK）、Spring Boot 4.2.1（Spring Framework 7.1.1、Jackson 3.1.9）、Spring Data JPA / Hibernate 7.4.18、Spring AI 2.1.1 + 实验性 Spring AI Agent 0.8.1、MySQL 8、Maven 多模块 REST
- 前端：React 19.3.1、TypeScript 7.1.2、Vite 8.4.6、Ant Design 6.7.5 / Ant Design X 2.10.0、Tailwind CSS 4.3.5、`@tanstack/react-query`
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

## 模块 #3：向量看板

把通用岗位沟通、检查记录与岗位 JD 作为文本语料入库，提供概览统计、向量检索（分数条 + 命中词高亮）、会话列表与对话查看、JD 展示/编辑、粘贴导入、删除记录、高频词与库状态。后端位于 `backend/module-vector`（包 `com.xiaole.workbench.vector`），前端位于 `frontend/src/pages/vector`，菜单项「向量看板」在 `frontend/src/modules.ts` 注册，默认模块仍为总裁看板。

### TF-IDF 算法、入库脱敏与去重

- **分词**：中文按单字 / bigram / trigram 展开，英文与数字按 `[a-z][a-z0-9+#.\-]{1,}|[0-9]+k?` 切词，词长上限 64；与移植源 `server/src/actions.ts` 口径一致。
- **权重**：`tf = 1 + log(c)`，`idf = log((n + 1) / (df + 0.5)) + 1`；全量 `rebuild` 写回 `vector_terms` 与 `vector_postings`（L2 归一化），检索用余弦相似度打分并保留 3 位小数；空 query 返回最近记录且 `score = 0`。
- **去重**：去重键 `会话|时间|发送方|正文` 经 **cyrb53** 双路哈希写入 `vector_docs.hash`（唯一索引）；重复入库不新增记录，仅补齐新带入的 JD。
- **入库脱敏（功能亮点）**：入库前按正则依次打码身份证 `[身份证已打码]`、手机号 `[手机号已打码]`、邮箱 `[邮箱已打码]`、12 位以上长号码 `[长号码已打码]`；JD 与粘贴导入同样走脱敏。
- **演示数据与边界**：`POST /api/vector/seed` 仅空表灌入 26 条全虚构演示数据（示例科技 / 示例云服 / 示例数据、演示联系人A/B/C、Java后端/全栈开发/前端开发/数据工程、杭州/深圳/广州、15k/16k/18k/20k，覆盖 `them/me/system/log` 四种发送方，日期相对启动时间偏移）；与既有模块一致，启动时空表自动灌入，**不再移植源版 `requestSync`**（不读取任何本地私人文件、不派发 agent），`syncRequestedAt` 恒为 `null`。
- **局限（如实说明）**：这是**稀疏字 n-gram TF-IDF 向量**，不是语义 embedding，不调用外部模型接口；召回依赖字面词形重合，无法理解同义改写或跨语言语义，也不适合超大规模语料的全量 `rebuild`。

### 截图（真实 MySQL + 后端 + 前端 REST 渲染）

桌面 1440×900（检索「慢 SQL」命中 2 条，含分数条、高亮与库状态统计）：

![向量看板桌面截图](docs/screenshots/vector-desktop.png)

移动 390×844（会话列表、虚构岗位 JD 与演示对话）：

![向量看板移动截图](docs/screenshots/vector-mobile.png)

两张截图由无头 Chrome 通过 CDP 锁定视口，访问本地前端 `#/vector`、经 Vite 代理真实调用 Spring Boot `/api/vector/*`（连隔离 MySQL 演示库）后截取，展示 `vector_docs` 中 26 条演示记录、4 个会话、3 家公司与 1152 词，与 `GET /api/vector/overview` 一致。

### REST 接口

统一使用 `common.ApiResponse` 包装（`{ok,message,data}`），参数错误返回 400 与明确信息；响应字段 camelCase 与移植源一致。

| 方法与路径 | 说明 | `data` 返回 |
| --- | --- | --- |
| `GET /api/vector/overview` | 全量概览：条数/会话/公司/词表/时间范围/来源/发送方/高频词/最近记录/入库时间 | `{total,conversations,companies,vocab,chatCount,logCount,tsFrom,tsTo,sources,senders,companyList,conversationList,topTerms,recent,lastIngestAt,syncRequestedAt}` |
| `GET /api/vector/search?query=&company=&sender=&since=&conversationId=&limit=20` | TF-IDF 余弦检索，`query` 为空返回最近记录 `score=0`，支持公司/发送方/起始日期/会话过滤 | `{results:[{score,doc}],queryTerms,matchedTerms}` |
| `POST /api/vector/docs` | 批量入库 `{docs:[...≤500],sourceLabel}`，脱敏 + cyrb53 去重 + 重建索引（重复仅补 JD） | `{added,total,vocab}` |
| `POST /api/vector/import-text` | 粘贴导入 `{text,sourceLabel}`，自动识别 JSON / JSONL / 纯文本逐行 | `{added,total,vocab,parsed}` |
| `PUT /api/vector/conversations/{conversationId}/jd` | 补录/修改该会话全部消息的 `{jd}`，空串清除 | `{updated}` |
| `DELETE /api/vector/docs/{id}` | 删除一条记录并重建索引 | `{total,vocab}` |
| `POST /api/vector/seed` | 仅空表灌入 26 条虚构演示数据，重复调用 `seeded=0` | `{seeded,total,vocab}` |

字段长度与移植源 `docInputSchema` 一致：`text` 1..20000、`jd` ≤20000、`source` ≤200、`conversation_id` ≤300、`company`/`contact` ≤200、`job_title` ≤300、`city`/`salary` ≤100、`sender` ≤30、`ts` ≤40、`query` ≤200、`limit` 1..200。四张表 `vector_docs` / `vector_terms` / `vector_postings` / `vector_meta` 建表 SQL 位于 `backend/app/src/main/resources/db/schema.sql`，Hibernate `ddl-auto: validate` 校验通过。

## 模块 #4：外包看板

登记把活外包给各模型的记录：每次外包时记下模型、任务类型、简述、来源、状态与结果，验收后回填。页面含总览 / 记录 / 模型三视图：总览有今日/本周/累计/进行中统计卡、整体完成率、各模型任务数（今日/本周/累计/完成率）、按任务类型计数与最近记录；记录列表支持按模型/类型/状态筛选、新增/编辑弹窗、删除确认；模型卡片展示各模型分工、累计任务、完成率、最近一次使用与最近记录。后端位于 `backend/module-outsourcing`（包 `com.xiaole.workbench.outsourcing`），前端位于 `frontend/src/pages/outsourcing`，菜单项「外包看板」在 `frontend/src/modules.ts` 注册，默认模块仍为总裁看板。

口径说明：这里登记的是外包记录，不是各平台的官方用量计量，没登记的不算。完成率 = 已完成 ÷ 已了结（已完成+失败+已弃用），进行中不进分母；本周以周一为一周开始（Asia/Shanghai）。总览统计由后端 `GET /api/outsourcing/overview` 计算，前端直接使用。

模型枚举：`workbuddy` / `yuanbao` / `chatgpt` / `gemini` / `grok` / `xiaoyang`；任务类型：文案 / 脚本分镜 / 截图识别 / 资料初筛 / 本地整理 / 代码 / 视频生成 / 分析 / 其他；状态：进行中 / 已完成 / 失败 / 已弃用。

### 截图（真实 MySQL + 后端 + 前端 REST 渲染）

桌面 1440×900：

![外包看板桌面截图](docs/screenshots/outsourcing-desktop.png)

移动 390×844：

![外包看板移动截图](docs/screenshots/outsourcing-mobile.png)

两张截图由无头 Chrome 通过 CDP 锁定视口，访问本地前端 `#/outsourcing`、经 Vite 代理真实调用 Spring Boot `/api/outsourcing/*`（连隔离 MySQL 演示库）后截取，展示 `outsourcing_records` 中 18 条演示记录的统计（今日 4、本周 10、累计 18、进行中 2、整体完成率 88%），与 `GET /api/outsourcing/overview` 返回一致。

### REST 接口

统一使用 `common.ApiResponse` 包装（`{ok,message,data}`），参数错误返回 400 与明确信息；响应字段 camelCase 与移植源一致。

| 方法与路径 | 说明 | `data` 返回 |
| --- | --- | --- |
| `GET /api/outsourcing/records?limit=500` | 查询记录，按发生日期/时间/id 倒序，`limit` 1..1000 | `{records:[...]}` |
| `GET /api/outsourcing/overview` | 总览：今日/本周/累计/进行中/整体完成率/各模型计数与完成率/按类型计数/最近 8 条 | `{todayDate,weekStartDate,today,week,total,running,overallRate,models,types,recent}` |
| `POST /api/outsourcing/records` | 新增记录（`occurredDate` 为 `YYYY-MM-DD`、`occurredTime` 为 `HH:MM` 可空、模型/类型/状态枚举、`summary` 1..500、`source` ≤200、`result` ≤1000、`newSession` 布尔可空） | 记录对象 |
| `PUT /api/outsourcing/records/{id}` | 部分更新，只传要改的字段，`occurredTime`/`newSession` 可显式置 `null` | 记录对象 |
| `DELETE /api/outsourcing/records/{id}` | 删除一条记录（不存在时 `deleted=false`，不报错） | `{deleted,id}` |
| `POST /api/outsourcing/seed` | 仅空表灌入 18 条虚构演示数据，重复调用 `seeded=0` | `{seeded,total}` |

表 `outsourcing_records` 建表 SQL 位于 `backend/app/src/main/resources/db/schema.sql`，Hibernate `ddl-auto: validate` 校验通过。

## 模块 #5：智能代理

问一句投递进度，智能代理决定调哪个工具、查库后拼装答复，并把每一步记成 trace。后端位于 `backend/module-agent`（包 `com.xiaole.workbench.agent`），前端位于 `frontend/src/pages/agent`，菜单项「智能代理」在 `frontend/src/modules.ts` 注册，默认模块仍为总裁看板。页面含统计卡（投递数 / 运行数 / 工具调用 / 两种模式次数 / 命中公司）、提问区（预置问题 chips、graph / plain / 双模式对比）、trace 时间线、投递列表（新增 / 编辑 / 删除）、运行历史，以及架构对照与工具清单卡。

### 实验版 Agent 与离线脚本模型（诚实说明）

整个工作台已升至 Spring Boot 4.2.1，本模块真实接入 Spring AI 2.1.1 + 实验性 Spring AI Agent 0.8.1：`graph` 模式用 `ModelGraphAgent` + `ToolCallLoop` 执行，`plain` 模式用普通 `ChatClient` 工具调用对照，两者共用同一组 `@Tool` 工具（`getApplicationStatus` / `listApplications`）真实查 MySQL。模型是实验项目提供的 `ScriptedChatModel` 离线脚本模型，脚本由确定性规则按问题生成（问题含某公司名调用 `getApplicationStatus`、含「全部 / 列表 / 哪些」调用 `listApplications`、都不匹配不调用工具并提示示例问题），结果可复现。**诚实边界：这不是真实 LLM，无 API Key、不联网；Spring AI Agent 仍是实验版，API 可能变化**，演示数据全部虚构。

### 两种模式对照

| 模式 | 呈现 | trace 步骤标题 |
| --- | --- | --- |
| `graph` 图式 Agent | 模型决策 / 工具执行 / 生成答复是显式节点，trace 可观测，节点之间可挂检查点与人工介入（真实 ModelGraphAgent/ToolCallLoop 执行） | `node:model 决策` → `node:tool 执行` → `node:model 生成答复` |
| `plain` 普通 ChatClient | 工具调用环隐藏在 ChatClient 内部，调用方只看到最终答复（真实 ChatClient 执行） | `chatclient:model` → `chatclient:tool-loop` → `chatclient:final` |

两种模式共用同一脚本与工具，答复内容等价，区别在执行框架与 trace 可观测性。工具清单：`getApplicationStatus(company)` 按公司名查岗位 / 状态 / 下一步；`listApplications()` 列出全部投递及状态。

### 截图（真实 MySQL + 后端 + 前端 REST 渲染）

桌面 1440×900：

![智能代理桌面截图](docs/screenshots/agent-desktop.png)

移动 390×844：

![智能代理移动截图](docs/screenshots/agent-mobile.png)

两张截图由无头 Chrome 通过 CDP 锁定视口，访问本地前端 `#/agent`、经 Vite 代理真实调用 Spring Boot `/api/agent/*`（连隔离 MySQL 演示库）后截取，展示 6 条虚构投递与 4 条演示运行的统计（投递 6、运行 4、工具调用 4、graph 2、plain 2、命中公司 3），与 `GET /api/agent/overview` 返回一致；顶部菜单 7 个模块完整可见，移动端无横向溢出。

### REST 接口

统一使用 `common.ApiResponse` 包装（`{ok,message,data}`），参数错误返回 400 与明确信息；响应字段 camelCase。

| 方法与路径 | 说明 | `data` 返回 |
| --- | --- | --- |
| `GET /api/agent/overview` | 统计 + 工具清单 + 两种模式对照说明 | `{applicationCount,runCount,graphRuns,plainRuns,totalToolCalls,matchedRuns,tools,modes}` |
| `GET /api/agent/applications` | 投递列表（id 升序） | `{applications:[...]}` |
| `POST /api/agent/applications` | 新增投递（`company/role/status` 必填 ≤100、`nextStep` ≤500、公司唯一，重复 400） | 投递对象 |
| `PUT /api/agent/applications/{id}` | 部分更新（不存在 400，公司唯一校验同新增） | 投递对象 |
| `DELETE /api/agent/applications/{id}` | 删除投递（不存在时 `deleted=false`） | `{deleted,id}` |
| `POST /api/agent/ask` | 提问 `{question, mode?}`，`question` 必填 ≤500，`mode` 默认 `graph`、只允许 `graph|plain`；每次落运行记录 | `{run:{...含 trace 数组},answer,toolCalls,matchedCompany}` |
| `GET /api/agent/runs?limit=50` | 运行历史倒序含 trace，`limit` 1..200 | `{runs:[...]}` |
| `DELETE /api/agent/runs/{id}` | 删除运行记录（不存在时 `deleted=false`） | `{deleted,id}` |
| `POST /api/agent/seed` | 仅空表灌入演示数据，幂等（见下） | `{seeded,total}` |

表 `agent_applications`（`company` 唯一）与 `agent_runs`（`mode/question/matched_company/answer/tool_calls/trace_json/created_at`）建表 SQL 位于 `backend/app/src/main/resources/db/schema.sql`，Hibernate `ddl-auto: validate` 校验通过。seed 口径与既有模块一致：启动时投递表为空自动灌入 6 条虚构投递，运行表为空时用同一 ask 逻辑真实生成 4 条演示运行（graph / plain 各 2 条）；`POST /api/agent/seed` 幂等，`seeded` 为本次灌入投递条数（非空表为 0、不覆盖已有数据），`total` 为投递总数。

## 模块 #6：微信看板（开源脱敏版）

把消息会话做成快照看板：会话列表（未读角标、最后消息预览）、消息气泡详情（`me` 右 / `them` 左 / `system` 居中）、按会话名与消息正文搜索、数据源状态（在线 / 最近快照时间 / 快照帧数）、手动刷新快照与过期清理。后端位于 `backend/module-messaging-monitor`（包 `com.xiaole.workbench.messaging`），前端位于 `frontend/src/pages/messaging-monitor`，菜单项「微信看板」在 `frontend/src/modules.ts` 注册，路由 `#/messaging-monitor`，默认模块仍为总裁看板。

### 诚实边界：不接真实微信

这是高敏感面板的**脱敏移植**，只保留抽象，不带任何真实能力：

- 后端只依赖 `SnapshotSource` 接口（`name()` / `online()` / `capture()` 返回会话与消息快照），内置唯一实现 `DemoSnapshotSource` 生成 5 个全虚构演示会话、14 条虚构消息（「演示会话A · 项目协作」「演示群聊D · 运动打卡」等，时间相对抓取时刻偏移）。
- **不包含**真实微信控制、截屏、自动化点击打字、会话抓取或任何真实联系人 / 公司 / 消息内容；仓库里没有这类代码。
- 若要接自己的真实数据源，请自行实现 `SnapshotSource` 并替换 Spring Bean，同时**自行负责**数据来源的合法授权、平台条款与隐私合规。
- 鉴权为演示口径：请求头 `X-Workbench-Role: VIEWER|ADMIN`，VIEWER 只读，ADMIN 可刷新 / 清理 / seed，缺失或无效角色返回 403；不硬编码任何真实密码，生产使用请替换为正式登录鉴权。前端提供 VIEWER / ADMIN 切换演示该口径。
- 快照留存默认 **7 天**（`messaging.monitor.retention-days`，环境变量 `MESSAGING_MONITOR_RETENTION_DAYS`），过期快照连同其会话与消息在刷新、启动与手动清理时删除；前端状态自动拉取间隔默认 **60 秒**（`messaging.monitor.refresh-interval-seconds`，环境变量 `MESSAGING_MONITOR_REFRESH_INTERVAL_SECONDS`），自动拉取只读状态、不触发抓取。

### 截图（真实 MySQL + 后端 + 前端 REST 渲染）

桌面 1440×900：

![微信看板桌面截图](docs/screenshots/messaging-desktop.png)

移动 390×844：

![微信看板移动截图](docs/screenshots/messaging-mobile.png)

两张截图由无头 Chrome 通过 CDP 锁定视口，访问本地前端 `#/messaging-monitor`、经 Vite 代理真实调用 Spring Boot `/api/messaging/*`（连隔离 MySQL 演示库）后截取，展示 5 个演示会话、14 条消息、6 条未读与留存 7 天，与 `GET /api/messaging/status` 一致；移动端 8 个菜单项完整可见、无横向溢出。

### REST 接口

统一使用 `common.ApiResponse` 包装（`{ok,message,data}`），参数错误返回 400、角色不符返回 403，均带明确信息；响应字段 camelCase。全部接口需请求头 `X-Workbench-Role: VIEWER|ADMIN`。

| 方法与路径 | 说明 | `data` 返回 |
| --- | --- | --- |
| `GET /api/messaging/status` | 数据源名称/在线、最近快照时间、帧数、会话/消息/未读计数、留存天数、刷新间隔、当前角色 | `{sourceName,sourceOnline,latestSnapshotAt,snapshotCount,conversationCount,messageCount,unreadCount,retentionDays,refreshIntervalSeconds,role}` |
| `GET /api/messaging/conversations?query=` | 最新快照会话列表；`query` 可选，按标题/预览/消息正文/发送者包含匹配 | `{snapshotAt,conversations:[...]}` |
| `GET /api/messaging/conversations/{id}` | 会话详情与全部消息气泡（不存在 400） | `{conversation,messages:[...]}` |
| `POST /api/messaging/refresh` | 手动抓一帧新快照落库并清理过期帧（ADMIN，VIEWER 返回 403） | `{snapshotId,capturedAt,conversationCount,messageCount,prunedSnapshots}` |
| `POST /api/messaging/cleanup` | 清理超过留存期的快照及其会话/消息（ADMIN） | `{deletedSnapshots,retentionDays,cutoff}` |
| `POST /api/messaging/seed` | 仅空表时抓一帧演示快照，幂等（ADMIN） | `{seeded,total}` |

表 `messaging_snapshots` / `messaging_conversations` / `messaging_messages` 建表 SQL 位于 `backend/app/src/main/resources/db/schema.sql`，Hibernate `ddl-auto: validate` 校验通过。seed 口径与既有模块一致：启动时快照表为空自动抓一帧演示快照并清理过期帧，`POST /api/messaging/seed` 幂等（`seeded` 为本次新建快照数 0/1，`total` 为快照总数，不覆盖已有数据）。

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

## 规则引擎与流程引擎（额外新增，不占每日名额）

本模块为额外新增，不属于原 18 面板顺序表，也不占每日一个模块名额。后端位于 `backend/module-ruleflow`（包 `com.xiaole.workbench.ruleflow`），前端位于 `frontend/src/pages/ruleflow`，菜单项「规则流程」在 `frontend/src/modules.ts` 注册。它并非孤立演示：规则命中可触发流程，流程终态回调更新知识库、抽奖、总裁看板的业务状态，两个方向都有真实代码路径与演示记录。

### 规则引擎与流程引擎的区别

**规则引擎回答「这件事该怎么判」，流程引擎回答「这件事走到哪一步了」**：规则做无状态的判断，流程做有状态的推进。两者是「分工 + 组合」，不是二选一；组合的典型例子是报销金额由规则判定，再决定审批链长度（小额主管一签，大额增加总监节点）。本项目使用「可配置判断 / 可追踪流转」描述能力，不宣称智能决策或全自动流转。

| 维度 | 规则引擎 | 流程引擎 |
| --- | --- | --- |
| 本质 | 条件表达式 + 动作的决策表（判断「该怎么判」） | 节点状态机 + 任务分配（推进「走到哪一步」） |
| 状态 | 无状态：同一组输入与同一版本得出同一结论 | 有状态：实例、任务、当前节点与历史随审批推进而变更 |
| 时间 | 一次求值即结束，关注版本生效时间与执行时间 | 跨分钟/天持续存在，关注截止时间、催办与超时 |
| 典型输入 | 业务字段快照（如 `prizeValue`、`overdueMinutes`、`requestedScope`） | 流程定义、流程变量、处理人动作（通过/驳回/转办/催办） |
| 典型输出 | 命中规则、逐条条件解释、动作（TAG/ROUTE/INTERCEPT/BONUS） | 当前节点、待办任务、实例终态与完整审批历史 |
| 失败处理 | 条件未命中不报错，按冲突策略取首个命中或叠加全部命中并落解释日志 | 幂等键拦截重复提交、乐观锁返回 409、驳回退回发起人/上一节点并留痕 |
| 例子 | 领奖金额 ≥ 200 元 → `ROUTE(approvalChain=large)`；同一平台+同一活动重复参与 → `INTERCEPT` | 大额领奖：主管 + 财务会签（全部通过才流转）→ 终态回调更新抽奖结果备注 |

### 架构图

```mermaid
flowchart LR
    subgraph Biz[既有业务面板]
        KB[module-knowledge<br/>文档发布/检索]
        LOT[module-lottery<br/>领奖/重复参与]
        EXEC[module-executive<br/>任务超时催办]
    end
    subgraph RF[module-ruleflow]
        RE[规则引擎<br/>决策表 + AND/OR 条件<br/>版本发布/回滚 + 可解释日志]
        WF[流程引擎<br/>状态机/会签或签/驳回/转办<br/>幂等 + 乐观锁 + 超时催办]
        EV[(ruleflow_integration_events<br/>联动事件留痕)]
        CB[BusinessCallback<br/>同进程回调 SPI]
    end
    KB -->|发布门控/敏感判定| RE
    LOT -->|金额阈值/重复拦截| RE
    EXEC -->|超时判定| RE
    RE -->|ROUTE 决定审批链| WF
    WF --> EV
    EV --> CB
    CB -->|PUBLISHED / REJECTED| KB
    CB -->|领奖结果备注| LOT
    CB -->|催办次数与时间| EXEC
```

### 关键设计（机制 + 边界 + 怎么验证）

1. **规则与代码解耦热更新，版本钉住在途请求**：规则条件与动作存 `rule_versions.conditions_json / actions_json`，改版生成新版本，`publish` / `rollback` 只切换 `ACTIVE` 指针，历史版本与 `rule_execution_logs` 永久保留。单次 `evaluate` 在开始时读取一次 ACTIVE 版本快照，同一次请求内版本钉住，热更新只影响后续请求。边界：不支持表达式脚本或动态类加载，仅支持内置运算符（`EQ/NE/GT/GTE/LT/LTE/IN/CONTAINS/NOT_EMPTY`）与四类动作。**验证**：`POST /api/ruleflow/rules/lottery_claim_threshold/evaluate` 对 `prizeValue=320` 在 v1 命中 `large`；`publish` v2（阈值 500）后同一样本未命中；`rollback` v1 后恢复 `large`。
2. **版本灰度 + 影子评估（实现边界如实说明）**：本模块实现的是 DRAFT/ACTIVE/ARCHIVED 版本管理与显式发布/回滚，**未实现**按流量百分比灰度、按用户分桶灰度与影子评估（shadow evaluation），不把「可发布可回滚」冒充灰度能力。后续可在 `RuleEngineService.evaluate` 的 ACTIVE 版本选择处按百分比或标签分流，并对影子版本只落日志不采用动作。**验证**：`GET /api/ruleflow/rules/lottery_claim_threshold` 可见 `v1(ACTIVE)` 与 `v2(DRAFT)` 并存；发布/回滚接口返回目标版本状态。
3. **幂等重复提交不重复推进**：`workflow_tasks.idempotency_key` 与 `workflow_task_history.idempotency_key` 落库；同一幂等键重复请求直接返回 `idempotentHit=true` 与首次结果，任务已非 `PENDING` 时也返回明确结果，不二次流转。**验证**：同一 `idempotencyKey` 连续两次 `POST /api/ruleflow/tasks/{id}/approve`，第一次 `idempotentHit=false`，第二次 `true`，审批历史中该键仅 1 条。
4. **乐观锁防并发覆盖**：`workflow_instances` 与 `workflow_tasks` 均带 `@Version version`，任务动作可传 `expectedVersion`；并发审批只有一个成功，另一个返回 HTTP 409「乐观锁冲突」并给出中文提示。**验证**：两个并发 `approve` 请求使用同一 `expectedVersion`，实际返回 `200 / 409` 各一次。
5. **超时扫描到期升级（分钟级精度，自动通过默认关闭）**：节点可配 `timeoutMinutes`，到期未完成任务经手动触发 `POST /api/ruleflow/instances/scan-timeouts`（或外部定时调度按分钟级调用）记录 `reminder_count + 1`、`last_reminded_at` 与 `REMIND` 历史；**不承诺秒级精度，超时不自动通过**。**验证**：将隔离库任务 `due_at` 置为过去 10 分钟后调用扫描接口，返回 `remindedTasks >= 1`，任务催办次数与时间非空。

### 与 Drools / Flowable 的取舍

先承认成熟方案的优势：**Drools** 提供 Rete 算法、DRL 规则语言与 DMN 决策模型，适合复杂规则推理与大量规则冲突求解；**Flowable** 提供 BPMN 2.0 标准建模、异步执行器、历史库与集群能力，适合跨系统长流程与图形化流程治理。本模块自研轻量版换来的是：依赖少（仅复用现有 Spring Data JPA / MySQL，不引入独立引擎与表空间）、与业务表同库同事务、源码可读易改；放弃的是：复杂推理链（无 Rete / DRL / DMN）、**不兼容 BPMN**、无内置集群调度与图形化建模器。

适用边界（**建议写法，非压测实测结论；本模块未做压测，不提供性能数字**）：规则数量在数百级、并发在千级以内、单流程节点数十个的演示与个人工作台场景够用；规则规模或跨系统编排复杂度上升时，应迁至 Drools / Flowable。迁移路径：控制器与 `RuleEngineService` / `WorkflowService` 作为接口隔离层，业务模块只依赖这两个 service 与 `BusinessCallback`，换引擎时替换实现、保留业务调用与联动事件表，不重写业务代码。

### 接口表

统一返回 `common.ApiResponse` 的 `{ok, message, data}`（总裁看板员工列表沿用既有 `{employees}` 契约）。规则流程模块 26 个接口 + 业务模块联动 3 个接口，共 **29 个**。

| 方法与路径 | 说明 | `data` 关键字段 |
| --- | --- | --- |
| `GET /api/ruleflow/rules` | 规则列表（含全部版本） | `RuleDto[]` |
| `GET /api/ruleflow/rules/{code}` | 单条规则详情 | `RuleDto` |
| `POST /api/ruleflow/rules` | 创建规则及 v1（可指定 `publish`） | `RuleDto` |
| `PUT /api/ruleflow/rules/{code}` | 更新规则元信息/启停/冲突策略 | `RuleDto` |
| `DELETE /api/ruleflow/rules/{code}` | 删除规则及其全部版本 | `{deleted, code}` |
| `POST /api/ruleflow/rules/{code}/versions` | 改版生成新版本（DRAFT 或同步发布） | `RuleVersionDto` |
| `POST /api/ruleflow/rules/{code}/publish` | 发布指定版本为 ACTIVE | `RuleVersionDto` |
| `POST /api/ruleflow/rules/{code}/rollback` | 回滚到历史版本 | `RuleVersionDto` |
| `POST /api/ruleflow/rules/evaluate` | 执行全部或指定规则（逐项解释并落日志） | `{outcomes, actions, decision, logIds}` |
| `POST /api/ruleflow/rules/{code}/evaluate` | 执行指定规则（试运行） | 同上 |
| `GET /api/ruleflow/logs` | 命中日志查询（`ruleCode`/`businessType`/`businessId`/`limit`） | `LogDto[]`（含逐条件解释） |
| `GET /api/ruleflow/workflows` | 流程定义列表（含节点链） | `WorkflowDefinitionDto[]` |
| `POST /api/ruleflow/workflows` | 新建/更新流程定义 | `WorkflowDefinitionDto` |
| `GET /api/ruleflow/instances` | 流程实例列表（可按状态/业务筛选） | `InstanceDto[]` |
| `POST /api/ruleflow/instances` | 发起流程实例（带流程变量） | `InstanceDto` |
| `GET /api/ruleflow/instances/{id}` | 实例详情（任务 + 历史 + 联动事件） | `{instance, tasks, history, events}` |
| `GET /api/ruleflow/instances/{id}/history` | 完整审批历史 | `HistoryDto[]` |
| `POST /api/ruleflow/instances/scan-timeouts` | 超时扫描催办（不自动通过） | `{remindedTasks, tasks, message}` |
| `GET /api/ruleflow/tasks` | 待办/已办任务查询（`status`/`assignee`） | `TaskDto[]` |
| `POST /api/ruleflow/tasks/{id}/approve` | 通过（幂等键 + 乐观锁 + 会签/或签） | `ApproveResult` |
| `POST /api/ruleflow/tasks/{id}/reject` | 驳回退回（发起人/上一节点） | `ApproveResult` |
| `POST /api/ruleflow/tasks/{id}/transfer` | 转办（换处理人并留痕） | `TaskDto` |
| `POST /api/ruleflow/tasks/{id}/remind` | 手动催办单条任务 | `TaskDto` |
| `GET /api/ruleflow/integrations/events` | 跨模块联动事件查询 | `EventDto[]` |
| `POST /api/ruleflow/seed` | 规则流程幂等 seed | `{seeded, idempotent, rules, workflows}` |
| `GET /api/ruleflow/overview` | 页面总览统计与联动摘要 | `OverviewDto` |
| `POST /api/knowledge/documents/{id}/submit-review` | 联动：INDEXED 文档发起发布审批 | `{documentId, instanceId, eventId, status}` |
| `POST /api/lotteries/{id}/claim` | 联动：中奖条目按金额阈值发起领奖审批 | `{entryId, approvalChain, definitionCode, instanceId}` |
| `POST /api/employees/{name}/check-overdue` | 联动：员工任务超时判定并触发催办 | `{ruleMatched, overdueMinutes, instanceId, eventId}` |

### 业务结合点表

跨模块调用采用同进程 Service 接口 + `ruleflow_integration_events` 事件表 + `BusinessCallback` SPI 双向联动（代码注释已标明：生产环境可把 `IntegrationEvent` 写入消息队列，由消费者执行同样回调）。

| 业务场景 | 触发规则 | 流程 | 回调更新 |
| --- | --- | --- | --- |
| 知识库发布审批 | `knowledge_publish_gate`（restricted 不得发至 public） | `knowledge_publish`：INDEXED → 审核 → 发布 | 通过置 `PUBLISHED`，驳回置 `REJECTED` 并写 `review_note`；演示含走完与被驳回各一条 |
| 抽奖领奖金额阈值 | `lottery_claim_threshold`（v1：`prizeValue >= 200` → `large`） | 小额 `lottery_claim_small` 主管一签；大额 `lottery_claim_large` 主管+财务会签 | 通过/驳回更新 `lottery_entries.result_note`；改规则阈值即改审批链 |
| 重复参与拦截 | `lottery_duplicate_entry`（`duplicateCount >= 1` 且 `platform` 非空 → `INTERCEPT`） | 不发起流程，直接拦截 | 接口返回「规则拦截：重复参与拦截」，落命中日志与 `INTERCEPTED` 事件 |
| 总裁任务超时催办 | `executive_task_overdue`（`overdueMinutes >= 60` 且 `status != done` → `TAG + ROUTE(REMIND)`） | `executive_overdue_remind` + 超时扫描催办 | 更新员工 `reminder_count` / `reminded_at`，留 `REMIND` 历史与 `CALLBACK_OK` 事件 |
| 敏感文档检索拦截 | `knowledge_sensitive_access`（`documentAccessScope=restricted` 且 `requestedScope != restricted` → `INTERCEPT`） | 不进入审批流，打分前过滤 | `public` 检索不到敏感文档且落命中日志；`restricted` 可见 |

### RAG 与业务结合点表

| 结合点 | 实现方式 | 演示证据 |
| --- | --- | --- |
| 文档来源业务化 | `knowledge_documents` 新增 `source_module / business_ref_type / business_ref_id / review_note`；演示文档标注「抽奖规则说明与领奖流程」`module-lottery`、`员工手册与任务规范` / `受限薪酬测算表` `module-executive`；100MB 大 PDF 基准文档保留原口径与评测集 | 知识库文档列表显示来源模块与关联业务 ID |
| 引用跳回业务记录 | `SearchHitDto` 增加 `sourceModule / businessRefType / businessRefId / targetModuleRoute`，`citation` 附 `业务引用[类型#ID · 页码]`；前端引用可点击跳 `#/lottery`、`#/executive` | 检索「抽奖领奖金额阈值」返回 `lottery_entry#4`、P.19、`#/lottery` |
| 发布审批 | `INDEXED` 文档经规则门控发起 `knowledge_publish`，终态回调更新 `PUBLISHED` / `REJECTED`；检索白名单同步包含 `PUBLISHED` | `CALLBACK_OK` / `CALLBACK_REJECTED` 事件与文档状态对应 |
| 敏感拦截 | 权限前置过滤后再由 `knowledge_sensitive_access` 规则逐文档判定，命中则打分前移除并落日志 | `public` 查询结果排除敏感文档且 `permissionFilter.ruleInterceptedDocuments >= 1` |

### 演示数据说明

规则流程 seed 幂等（空表灌入，重复调用返回 `seeded=false, idempotent=true`）：11 条规则定义（风控规则组含黑名单拦截/大额转人工/频次限制/设备风险/可信快速通过/默认，抽奖阈值 v1 ACTIVE + v2 DRAFT、重复参与拦截、敏感文档权限、发布门控、超时判定）、6 个流程定义（报销流金额决定是否加总监节点、请假流天数决定是否加 HR 节点、知识库发布、小额/大额领奖、超时催办）、命中日志与已完成/进行中/被驳回流转样例。演示单均标注 `scenario`，人名使用 `demo-employee-01` / `demo-reviewer-01` 等虚构标签，链接为 `example.com`，日期相对启动时间，不含真实个人信息或凭证。

### 截图（真实 MySQL + 后端 + 前端 REST 渲染）

桌面 1440×900：

![规则流程桌面截图](docs/screenshots/ruleflow-desktop.png)

移动 390×844：

![规则流程移动截图](docs/screenshots/ruleflow-mobile.png)

两张截图由无头 Chrome 通过 CDP 锁定视口，访问本地前端 `#/ruleflow`、经 Vite 代理真实调用 Spring Boot `/api/ruleflow/*`（连隔离 MySQL 演示库）后截取，可见规则决策表、节点状态着色的流程流转图与业务联动样例区。知识库页面因新增来源模块标注、引用跳转与敏感拦截提示，已同步更新 `docs/screenshots/knowledge-desktop.png` 与 `knowledge-mobile.png`。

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

后端启动时由 `spring.sql.init` 在 JPA 之前执行 `db/schema.sql` 建表，Hibernate 以 `ddl-auto: validate` 校验实体映射；若 `executive_employees` 为空则由 `EmployeeService` 执行 `db/seed.sql` 灌入 15 名演示员工（幂等，不覆盖已有数据），若 `lottery_entries` 为空则由 `LotteryService` 生成 9 条相对日期的演示抽奖（幂等，不覆盖已有数据），若 `knowledge_documents` 为空则由 `KnowledgeSeedService` 灌入 6 份虚构文档 / 3542 条父子 chunk / 7 条任务（幂等；`POST /api/knowledge/seed` 重复调用不重复造数据），若 `rule_definitions` 为空则由 `RuleflowSeedService` 灌入 11 条规则 / 6 个流程定义与流转样例（幂等；`POST /api/ruleflow/seed` 重复调用不重复造数据），若 `vector_docs` 为空则由 `VectorSeedService` 灌入 26 条全虚构演示记录与 TF-IDF 索引（幂等；`POST /api/vector/seed` 重复调用不重复造数据，不读本地私人文件），若 `outsourcing_records` 为空则由 `OutsourcingService` 灌入 18 条全虚构演示外包记录（幂等；`POST /api/outsourcing/seed` 重复调用不重复造数据），若 `agent_applications` 为空则由 `AgentService` 灌入 6 条全虚构演示投递、运行表为空时再用同一 ask 逻辑生成 4 条演示运行（幂等；`POST /api/agent/seed` 重复调用不重复造数据），若 `messaging_snapshots` 为空则由 `MessagingService` 经 `DemoSnapshotSource` 抓一帧全虚构演示快照（5 会话 / 14 消息，幂等；`POST /api/messaging/seed` 需 ADMIN 角色头、不重复造数据），各业务模块再以真实 record 生成联动演示记录。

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
| `MESSAGING_MONITOR_RETENTION_DAYS` | `7` | 微信看板快照留存天数 |
| `MESSAGING_MONITOR_REFRESH_INTERVAL_SECONDS` | `60` | 微信看板前端状态自动拉取间隔（秒） |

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
│   ├── module-ruleflow/            规则引擎与流程引擎模块（com.xiaole.workbench.ruleflow）
│   ├── module-vector/              向量看板模块（com.xiaole.workbench.vector）
│   ├── module-outsourcing/         外包看板模块（com.xiaole.workbench.outsourcing）
│   ├── module-agent/               智能代理模块（com.xiaole.workbench.agent）
│   ├── module-messaging-monitor/   微信看板模块（com.xiaole.workbench.messaging，脱敏演示版）
│   └── app/                        唯一 Spring Boot 启动入口 + application.yml + db/{schema,seed}.sql
├── frontend/
│   ├── src/App.tsx                 应用壳与菜单路由
│   ├── src/modules.ts              模块注册表
│   ├── src/theme.css               共用主题
│   ├── src/pages/executive/        总裁看板页面与 REST 请求层
│   ├── src/pages/lottery/          抽奖看板页面、REST 请求层与局部样式
│   ├── src/pages/knowledge/        知识库 RAG 页面、REST 请求层与局部样式
│   ├── src/pages/ruleflow/         规则流程页面、REST 请求层与局部样式
│   ├── src/pages/vector/           向量看板页面、REST 请求层与局部样式
│   ├── src/pages/outsourcing/      外包看板页面、REST 请求层与局部样式
│   ├── src/pages/agent/            智能代理页面、REST 请求层与局部样式
│   └── src/pages/messaging-monitor/ 微信看板页面、REST 请求层与局部样式
├── docs/screenshots/               桌面与移动真实截图
└── docker-compose.yml              MySQL 8 一键启动
```

## 演示数据说明

`backend/app/src/main/resources/db/seed.sql` 中的 15 名员工与任务文案均为虚构演示数据，不含真实个人信息、账号或凭证。抽奖看板的 9 条演示抽奖由 `LotteryService` 在空表时生成，主办方为「示例品牌A/示例科技/示例生活」等虚构名称，链接均为 `https://example.com/...`，奖品为耳机、图书、咖啡券等通用奖品，日期相对启动时间偏移；同样不含真实品牌活动、链接、账号或姓名。知识库 RAG 的 6 份文档、3542 条 chunk、7 条任务与 8 条评测样例由 `KnowledgeSeedService` 生成，产品型号「星桥智控 X200 工业网关」及安装/维护/规格参数全部虚构，不含真实姓名、手机号、邮箱、token 或公司信息；业务化来源文档（抽奖规则说明、员工手册与任务规范、面试准备资料与项目复盘、受限薪酬测算表）同样为虚构示例。规则流程模块的 11 条规则、6 个流程定义、命中日志与审批样例由 `RuleflowSeedService` 及各联动 seed 生成，处理人使用 `demo-employee-01` / `demo-reviewer-01` / `demo-finance-01` 等虚构标签，链接为 `example.com`，不含真实姓名、联系方式或凭证。向量看板的 26 条演示记录由 `VectorSeedService` 生成，公司仅用「示例科技/示例云服/示例数据」、联系人仅用「演示联系人A/B/C」、岗位/城市/薪资为通用演示值、JD 为虚构文本、日期相对启动时间偏移，不含真实姓名、真实公司、真实链接、账号、手机号、邮箱或凭证。外包看板的 18 条演示记录由 `OutsourcingService` 在空表时生成，覆盖 6 个模型、9 种任务类型与 4 种状态，简述/来源/结果均为「演示：…」「演示会话」等通用演示文案，日期相对启动时间偏移，不含真实姓名、公司、链接、账号或凭证。智能代理的 6 条演示投递由 `AgentService` 在空表时生成，公司仅用「示例金融科技 / 示例银行科技 / 示例云厂商 / 示例零售集团 / 示例医疗科技 / 示例物流平台」、岗位与状态为通用演示值、下一步为通用演示文案，4 条演示运行由同一 ask 逻辑真实生成；无真实 LLM、无 API Key，不含真实姓名、真实公司、链接、账号、手机号、邮箱或凭证。微信看板的 5 个演示会话与 14 条消息由 `DemoSnapshotSource` 在抓取时生成，会话名仅用「演示会话A/B/C/E」「演示群聊D」、发送者仅用「演示联系人A/B/C」「演示成员D1/D2」，正文均为虚构演示文案、时间相对抓取时刻偏移，不接真实微信、不含真实姓名、公司、联系方式、账号或凭证。替换成自己的数据时可直接编辑 seed / 演示数据生成逻辑，或通过界面/REST 增删改。

## 分支说明

| 分支 | 用途 | 状态 |
| --- | --- | --- |
| `main` | 主分支，已开源模块与前端依赖的稳定版本 | 持续维护 |
| `feat/frontend-deps-20270102` | 2027-01-02 前端依赖升级（React / Tailwind） | 已合并 `main` |
| `feat/vite8-ts7` | 2027-01-02 Vite 8 / TypeScript 7 大版本升级验证 | 已合并 `main`（build 通过） |

## 最近维护记录

- 2027-01-02：前端依赖升级——React / React DOM 19.2.5 → 19.3.1，`@types/react` 19.2.14 → 19.3.4，`@types/react-dom` 19.2.3 → 19.3.0，Tailwind CSS / `@tailwindcss/vite` 4.1.13 → 4.3.5；`npm run build`（`tsc --noEmit && vite build`）通过。模块内容未改动，仍为原 18 面板已开源 6/18。
- 2027-01-02：Vite 7.3.8 → 8.4.6、TypeScript 5.6.3 → 7.1.2（单独分支 `feat/vite8-ts7` 验证后合并）；`@vitejs/plugin-react` 保持 5.2.0（peer 已含 Vite ^8），Ant Design 6.7.5 / Ant Design X 2.10.0 未改；`npm run build` 通过。

## License

[MIT](LICENSE)
