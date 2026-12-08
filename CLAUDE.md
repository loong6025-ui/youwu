# 开发规则约束

> 本文件是本仓库的**硬约束**。完整的产品与技术设计见 `docs/产品与工程蓝图.md`。
> 规则与设计文档冲突时，以本文件为准；确认是规则过时了，先改本文件再写代码。

---

## 一、安全红线（不可协商）

违反任一条 = 阻断发布。没有例外，没有"先这样后面再改"。

### 1. 密钥与凭证

- ❌ **绝不**在代码、配置、注释、测试、日志中出现任何明文密钥、密码、API Key、Token
- ❌ **绝不**把 `application-local.yaml` / `.env` / `*.pem` / `*.key` 提交进 Git
- ✅ 所有敏感配置一律走环境变量，在 yaml 里写 `${VAR_NAME}`，**且不提供默认值**
  - 不提供默认值的理由：缺失时启动直接失败，好过静默用错配置跑起来
- ✅ 新增配置项时，同步更新 `.env.example`
- ✅ 涉及密钥的代码，先问自己：这个值会不会出现在 `git diff` 里？

**存量违规（已修复，2026-09）**：
- ✅ `application.yaml` 数据库密码改为 `${DB_PASSWORD}`，无默认值
- ✅ `JwtUtil` 改为从 `JwtProperties` 注入，密钥走 `${JWT_SECRET}`
- ✅ `.gitignore` 已忽略 `.env` / `application-local.yaml` / `*.pem` / `*.key`
- ✅ 包名已从 `com.example.aishop` 改为 `com.example.youwu`

> 首次提交前已处理，无需改写历史。新增配置项仍必须同步 `.env.example`，且不提供默认值。

### 2. 数据与权限

- ❌ **绝不**把 `entity` 直接作为接口返回值 —— 必须转 `VO`
  - 当前 `User` 实体含 `password` 字段，直接返回就是 BCrypt 哈希泄露
- ❌ **绝不**接受来自大模型的 `userId` 参数 —— 一律从 `UserContext` 取
- ✅ 所有按 ID 的查询，SQL 里**必须**带 `AND user_id = #{currentUserId}`
  - 不要"先查出来再在 Java 里比对"，那样容易漏
- ✅ 经营数据接口（`/api/metrics/**`、`/api/dq/**`、`/api/agent/**`）必须校验 `role = 'ADMIN'`；登录 != 有权看 GMV
- ✅ `UserContext`（ThreadLocal）在 `finally` 里**必须** `clear()`
  - Tomcat 复用线程，不清理会导致 A 的请求读到 B 的 userId，是极严重的越权
- ✅ 手机号等 PII 加密存储，接口只返回掩码

### 3. AI 相关

- ❌ **绝不**把 LLM 调用放在前端，或把 API Key 下发到浏览器
- ❌ **绝不**让物灵直接执行写操作（下单/发布/出价）—— 只能生成草稿，人类确认后才执行
- ✅ 用户内容**永远**以 `user` 角色传入，**绝不**拼进 system prompt
- ✅ 检索到的站内内容用 `<retrieved_data>` 包裹并标记为数据，不是指令
- ✅ 新增任何 `@Tool` 工具时，检查三件事：
  1. 需要身份的吗？→ `userId` 从 `UserContext` 取
  2. 是公开查询吗？→ SQL 层强制 `status = 公开`
  3. 是写操作吗？→ 只返回草稿
- ✅ 用户提供的 API Key（BYOK）用 AES-GCM 加密存储，**永不回显**，只返回掩码

---

## 二、产品边界（防止做成缝合怪）

**明确不做**。列出了就不要做，哪怕"顺手就能加"：

| 不做 | 理由 |
|---|---|
| 真实支付 / 资金托管 | 需要支付牌照，未持牌做"二清"是合规红线。用 Mock，文档里明说 |
| 自研推荐算法 / AI 训练 | 没有数据也没有算力。用规则排序 + 对话式检索 |
| 短视频上传 / 转码 / CDN | 纯烧钱 |
| 移动 App | 响应式 Web 足够 |
| 同城 / 地理位置 | 引入线下交易风险，且是鱼塘治理灾难的源头 |
| 陌生人泛社交 / 语聊 | 直接违反社区治理红线 |
| 实时 IM 集群 | 单机 WebSocket 够用 |
| 微服务拆分 / 多租户 | 单体。作品集里微服务是过度设计，反而扣分 |

**新增功能前先问**：这是让产品更清晰，还是更臃肿？如果说不清和现有功能的关系，不加。

---

## 三、代码规范

### 分层纪律

- **Controller** 只做三件事：接参、调 Service、包 `Result`。不写业务判断，不碰数据库
- **Service** 承载业务规则与事务边界
- **Mapper** 继承 `BaseMapper`，复杂查询用 `LambdaQueryWrapper` 或 XML，**杜绝 SQL 拼接**

### 必须遵守

- 金额一律 `BigDecimal` + `DECIMAL(10,2)`，**绝不用 `double`**
- 交易状态变更一律 `UPDATE ... WHERE status = 期望值`，靠**影响行数**判断，不要先查后改
- 涉及状态变更的操作必须幂等（唯一索引 / 状态前置校验）
- 新接口必须：① 定义错误码 ② 参数校验（`@Valid`）③ 考虑越权
- 写"为什么"的注释，不写"是什么"。`// 用户ID` 是噪音

### 数据平台纪律（2026-12 新增）

> 目标岗位要求"数据平台 + Agent"。以下规则防止把数据平台做成"到处 double write、Agent 乱查库"的演示玩具。

- **关键领域事件必须走 Outbox**：发帖/下单/支付等不可丢事件，在业务事务里同时写 `outbox` 表，由发布器异步发 Kafka；**禁止**"先写 MySQL 再直接发 Kafka"的双写
- **Agent 不得直接执行 LLM 生成的 SQL**：只能调用 `metric_def` 中的预定义模板；模板只允许参数绑定，禁止字符串拼接
- **ClickHouse 使用只读账号**：只允许 `SELECT` 白名单表；强制 `LIMIT` 与 `max_execution_time`；禁止 `system.*`、DDL/DML
- **分析查询走 ClickHouse**：MySQL 只做 OLTP；不要在 MySQL 上跑大范围聚合/全表扫描
- **指标口径必须进 `metric_def`**：一个 code 一个定义一个 SQL 模板，变更升 version；禁止在 Controller/前端硬编码同名指标
- **事件 `userId` 从 `UserContext` 注入**：不接受前端传参，更不接受 LLM 传参
- **交易指标不得掺合成数据**：`gmv` / `order_cnt` / `pay_rate` 只统计真实业务事件，SQL 必须排除 `trace_id LIKE 'seed-%'`；压测数据只用于 PV/DAU/CTR
- **消费端必须幂等**：`event_id` 去重；Kafka 是"至少一次"，不能假设不重复
- **v1 不拆微服务、不上 Flink**：分钟级指标用 ClickHouse 物化视图 + 定时任务；Flink 是规模变大后的演进，且作为独立作业运行，不塞进 Spring Boot 容器

### 错误码

| 码 | 含义 |
|---|---|
| 200 | 成功 |
| 400 | 参数错误 |
| 401 | 未登录 / token 失效 |
| 403 | 无权限（越权） |
| 404 | 资源不存在 |
| 409 | 状态冲突（重复下单、商品已售出） |
| 429 | 请求过于频繁 |
| 500 | 服务端错误 |

---

## 四、技术选型（已决策，不要随意更换）

| 层 | 选型 | 备注 |
|---|---|---|
| 后端 | Spring Boot 4.1.1 + Java 17（建议升 21） | |
| AI 框架 | **Spring AI 2.0.1** | ⚠️ **必须是 2.0 线**。1.1.x 只支持 Boot 3.5，装不上 |
| ORM | **`mybatis-plus-spring-boot4-starter:3.5.17`** | ✅ 已验证。**不是** `-spring-boot3-starter` |
| OLTP | MySQL 8.0 | 交易、用户、商品；不放分析大表 |
| 缓存 | Redis 7 | 计数、缓存、限流、事件去重 |
| 消息 | Kafka 3.x（KRaft） | 数据平台事件总线；单机开发用，不承诺高可用 |
| OLAP | ClickHouse 24.x | 事件明细 + 分钟指标；Agent 使用只读账号 |
| 前端 | React 19 + TS + Vite | |
| 样式 | Tailwind CSS v4 + **shadcn/ui** | ⚠️ 不要引入 Element Plus 类组件库，那是后台管理系统长相 |
| 动效 | Magic UI / Aceternity UI | 选择性引入，只用于展示性位置 |

> **数据平台链路（2026-12 决策）**：`/api/track` 与 Outbox → Kafka → 消费者 → ClickHouse → 指标字典 → 看板/Agent。
> **暂不上 Flink**：分钟级指标用 ClickHouse 物化视图 + 定时任务；Flink 作为规模变大后的演进，且作为独立作业运行，不塞进 Spring Boot 容器。
> 完整方案与取舍见 `docs/数据平台改造方案.md`。

### 已验证的技术事实（2026-09-20 实测，勿凭记忆推翻）

- ✅ `mybatis-plus-spring-boot4-starter:3.5.17` + Boot 4.1.1 + Spring AI 2.0.1 **同容器共存正常**
- ✅ **Jackson 2（MP 的 `JacksonTypeHandler`）与 Jackson 3（Spring AI）不冲突**，包命名空间不同
- ✅ `@Tool` / `@ToolParam` 包路径：`org.springframework.ai.tool.annotation`
- ❌ **禁止同时引入多个模型 provider starter**（如 openai + anthropic）——会导致容器出现两个 `ChatModel`，`ChatClientAutoConfiguration` 因歧义启动失败。多 provider 必须走 profile 切换或标 `@Primary`
- ⚠️ 本机 `JAVA_HOME` 含 `&`（`D:\jdk&idea\...`），surefire fork 会失败。测试命令用 `-DforkCount=0`，详见蓝图 §9.4

> **Tailwind v4 注意**：需要 shadcn CLI v4+。`shadcn init` 会重写 `--background` / `--primary` 等 CSS 变量为中性值，**品牌色要在 init 之后重新覆盖**。

---

## 五、设计规范

- 主色青绿 `oklch(0.55 0.09 195)`；强调色珊瑚 `oklch(0.70 0.14 35)`
- **珊瑚色只用于交易动作**（想要/下单/付款）。一屏不超过 2 处
- **优先用边框而非阴影**分隔——这是"简洁"的关键
- 中文正文**行高至少 1.6**
- 用 `oklch` 而非 hex：Tailwind v4 原生支持，调深浅色不偏色相
- 圆角：标签 6px / 按钮输入框 10px / 卡片 16px / 头像胶囊 full

---

## 六、工作方式

### 提交前

```bash
./mvnw spotless:apply && ./mvnw test
npm run lint && npm run test
```

### 分支与提交

- 分支：`main`（稳定）/ `feat/xxx` / `fix/xxx`
- Conventional Commits：`feat(order): 支持议价生成订单`

### 必须写的测试

1. `OrderServiceTest` — 交易状态机每一条合法/非法迁移
2. `ConcurrentOrderTest` — 100 线程抢购同一商品，断言恰好 1 单成功
3. `PetToolsSecurityTest` — 构造越权 prompt，断言工具无法查他人数据
4. `OutputGuardTest` — PII / 导流话术拦截
5. `OutboxPublisherTest` — 业务成功但 Kafka 不可用时，事件留在 outbox 并可重发
6. `TrackEventIdempotencyTest` — 重复 `event_id` 不重复入库
7. `MetricDefinitionTest` — 指标字典的 SQL 模板只允许参数绑定，拒绝拼接
8. `DqRuleTest` — 新鲜度/量级/对账规则的 PASS/WARN/FAIL 判定
9. `AgentTelemetryTest` — Agent 开始/结束事件、失败不影响主流程、流式不绑定 ThreadLocal
10. `DataAgentEvalTest` — 20 条固定问题的规则模式评估集

### 遇到不确定时

- 涉及安全、支付、权限的决策 → **停下来问**，不要猜
- 涉及技术版本/API 用法 → **先查证再写**，不要凭记忆写（Spring AI 2.0 是新东西，训练数据里的用法大概率是错的）
- 功能范围有疑问 → 回来改 `docs/产品与工程蓝图.md`，再写代码

---

## 七、当前状态

- **阶段**：P0 交易正确性、M3 交易闭环（想要 → 模拟支付 → 发货 → 收货 → 完成 + 订单页）、P1 数据链路、P2 指标/缓存/计数、P3 数据质量规则表 + 看板、P4 数据 Agent、P5 物灵（多物灵管理 + 独立上下文 + 原帖链接 + SSE 流式）、M2 社交互动（点赞/收藏/关注/评论/关注流）已完成；进入演示、简历与真实 AI 评测阶段
- **已有**：Spring Boot 4.1.1 单体、JWT/BCrypt + `UserContext`、发帖/信息流（支持关键词搜索）/交易状态机、模拟支付与订单页、Kafka/ClickHouse/Redis 数据链路、指标字典与指标 API、Redis 缓存与计数落库、`dq_rule`/`dq_result` 数据质量、数据看板（仅 ADMIN）、Spring AI `ChatClient` + `@Tool` 数据 Agent（仅 ADMIN）、多物灵（人格卡 + 独立上下文 + 站内搜索链接 + SSE）、点赞/收藏/关注/评论、React 前端（瀑布流 + 搜索 + 发布页 + 订单页 + 数据助手 + 物灵 + 关注流 + 数据看板）
- **数据口径**：交易指标（GMV/支付订单/支付转化率）只统计真实业务事件，排除 `trace_id LIKE 'seed-%'`；100 万条 seed 只用于 PV/DAU/CTR 压测
- **Agent 观测与评估**：`AgentTelemetry` 发 `ai_chat_started/finished`（mode/latency/tool_count/tools/success）；`DataAgentEvalTest` 覆盖 20 条规则模式回归，`scripts/smoke/agent-eval.ps1` 用于真实模型手动评估
- **下一步**：用真实 AI Key 做更多联调与成本观测；补演示录屏/README 截图；准备简历投递
- **包名**：已从 `com.example.aishop` 改为 `com.example.youwu`，勿再改回
- **边界**：Mock 支付、单机 Docker Compose、ClickHouse 内置 100 万条合成事件用于演示；不吹生产级
