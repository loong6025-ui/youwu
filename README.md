# 有物 YouWu

> **晒出你的物，也可以卖掉它。**
> 一个由 AI 桌宠物灵驱动的闲置流转社区 —— 内容与交易不分家。

<p>
  <img alt="Java" src="https://img.shields.io/badge/Java-17-orange">
  <img alt="Spring Boot" src="https://img.shields.io/badge/Spring%20Boot-4.1.1-brightgreen">
  <img alt="React" src="https://img.shields.io/badge/React-19-blue">
  <img alt="TypeScript" src="https://img.shields.io/badge/TypeScript-6-3178c6">
  <img alt="MySQL" src="https://img.shields.io/badge/MySQL-8.0-4479a1">
</p>

> **求职定位（2026-12）**：本项目同时作为「数据平台 + LLM Agent」方向的个人作品。
> 业务应用负责产生真实数据；数据平台负责采集（Kafka）、存储（ClickHouse）、指标与质量；数据 Agent 负责查数、归因、周报。
> 设计与取舍见 [`docs/数据平台改造方案.md`](docs/数据平台改造方案.md)。

---

## 这是什么

发布时只有一个编辑器，顶部一个开关 —— **「要卖吗？」**

- 关着 → 一条纯粹的分享
- 打开 → 这条内容就挂上了一件在卖的闲置

两者在**同一条信息流**里混排，共用同一套互动、同一套审核、同一套推荐。

**为什么这样设计**：闲鱼做过「社区 + 交易」的融合尝试 —— **鱼塘**，最高 160 万个塘、
日 400 万人在里面闲逛，**最终被关停**。原因是社区滋生的色情、售假，治理成本反噬了交易平台。
而跑通了的**得物**走的是另一条路：内容必须挂靠商品（动态里商品关联率 80%+）。

「有物」采用得物的路子，但用**一个开关**把表达欲还给了用户 ——
你不需要先决定"去集市还是去广场"，只需要"我要发点东西"。

更长远的差异化是 **物灵**（AI 桌宠）：它替你看摊答疑、替你搜索筛选，
还能**替你先去跟别人的物灵聊一轮**，聊完给你一份契合度报告和建议的开场白。

> 完整的产品与技术设计见 **[`docs/产品与工程蓝图.md`](docs/产品与工程蓝图.md)**。
> 开发规则约束见 **[`CLAUDE.md`](CLAUDE.md)**。

---

## 快速开始

### 0. 前置要求

| 依赖 | 版本 | 检查命令 |
|---|---|---|
| JDK | 17+ | `java -version` |
| MySQL | 8.0 | `mysql --version` |
| Docker Desktop | 最新稳定 | `docker compose version` |
| Node.js | 20+ | `node -v`（本项目在 24 上开发） |

> ⚠️ **JDK 安装路径不要包含空格或 shell 元字符**（如 `&`、`(`）。
> 路径里的 `&` 会让 Maven 启动测试进程时被 cmd 截断，报
> `'D:\jdk' 不是内部或外部命令`。这是本项目实际踩过的坑。

### 1. 建库

```bash
mysql -uroot -p < scripts/schema.sql
```

这会创建 `youwu` 库和所需的表。脚本可重复执行（内部是 `DROP TABLE IF EXISTS` + `CREATE`）。

### 2. 配置环境变量

复制模板并填入你自己的值：

```bash
cp .env.example .env
```

然后编辑 `.env`：

```ini
DB_PASSWORD=你的_MySQL_密码

# 生成一个随机密钥：openssl rand -base64 48
JWT_SECRET=至少32字节的随机字符串
```

> **`.env` 已被 `.gitignore` 忽略，永远不会被提交。**
> Spring Boot 启动时会自动读取它（见 `application.yaml` 的 `spring.config.import`），
> 因此**无需在 IDE 里配置任何环境变量**。
>
> 数据平台相关变量见 `.env.example`；本地至少需要 `CLICKHOUSE_PASSWORD`
> （`docker compose` 与 Spring Boot 共用同一个值，生成方式：`openssl rand -hex 16`）。

### 3. 启动数据平台（Redis / Kafka / ClickHouse）

> MySQL 继续用本机实例（3306 已被占用，避免迁移数据）；其余三个组件用 Docker Compose。

先启动 Docker Desktop，然后：

```bash
docker compose up -d
docker compose ps
```

看到 `youwu-redis`、`youwu-kafka`、`youwu-clickhouse` 都是 `healthy` 即可。
ClickHouse 自检：

```bash
curl http://localhost:8123/ping   # 返回 Ok.
```

> Kafka 首次启动会拉镜像并初始化 KRaft，约 30–60 秒。
> 如果报 `CLICKHOUSE_PASSWORD is required`，说明 `.env` 里没填，
> 执行 `openssl rand -hex 16` 生成一个填进去（不要提交）。
>
> 没起数据栈时应用也能启动：`CLICKHOUSE_ENABLED=false` 时不会创建 ClickHouse 客户端，
> `KAFKA_ENABLED=false` 时不会自动创建 topic。

### 4. 启动后端

```bash
./mvnw spring-boot:run
```

> Windows PowerShell 若提示 `./mvnw` 无法识别，用 `.\mvnw spring-boot:run`
> 或 `cmd /c mvnw spring-boot:run`。

看到这行就成功了：

```
Started YouwuApplication in 3.0 seconds
Tomcat started on port 8080
```

### 5. 启动前端

```bash
cd web          # ★ 前端工程在 web/ 子目录，必须先 cd 进去
npm install     # 首次运行需要
npm run dev
```

打开 **http://localhost:5173**。

### 6. 看效果

1. 右上角（左侧导航底部）点登录图标 → 切到「注册」→ 注册一个账号
2. 点左侧导航的 **＋** 进入发布页
3. 填个标题 → **直接发布** → 得到一条纯分享帖
4. 再发一条 → **打开「要卖吗？」开关** → 填价格 → 发布 → 得到一件在卖的闲置
5. 回到首页，两种内容混在同一条瀑布流里；顶部搜索框按标题、正文、标签、商品名过滤
6. 点进在卖的那条 → **想要** → 自动跳到「我的订单」→ **模拟支付**
7. 换卖家账号登录 → 订单页「我卖出的」→ **确认发货**
8. 换回买家 → **确认收货** → **确认完成并放款**

每一步都会产生真实订单事件，经 Outbox → Kafka → ClickHouse 进入交易指标。

---

## 前后端是怎么连起来的

```
浏览器  ──▶  http://localhost:5173/api/feed
                    │
                    │  Vite 开发服务器代理（vite.config.ts）
                    ▼
            http://localhost:8080/api/feed
                    │
                    │  JwtInterceptor 校验 Authorization: Bearer <token>
                    ▼
              Controller → Service → Mapper → MySQL
```

**关键点**：开发期由 Vite 把 `/api` 代理到后端（见 `web/vite.config.ts`），
所以浏览器看到的是**同源请求** —— 后端**不需要开 CORS**，
也不会把跨域配置带进生产环境。

如果你改了后端端口，同步修改 `web/vite.config.ts` 里的 `proxy.target`。

---

## 数据 Agent（Spring AI）

后端接口：`/api/agent/chat`、`/api/agent/weekly-report`；前端页面：`/agent`。

- **有 AI Key**：Spring AI `ChatClient` + Tool Calling，工具包括
  `listMetrics / queryMetric / compareMetric / checkDataQuality / draftWeeklyReport`。
- **无 Key**：自动规则降级，仍然用真实 ClickHouse / MySQL 指标回答；
  接口返回 `mode=rule-based`，不会 500。
- **调用观测**：每次数据 Agent / 物灵对话发 `ai_chat_started` / `ai_chat_finished`
  事件，带 `mode`、`latency_ms`、`tool_count`、`tools`、`success`
  （SSE 流式的工具调用发生在 Reactor 线程，`tool_count` 记为 0）；看板的
  「AI 调用」卡片来自 `ai_call_cnt` 指标。埋点异步发送，失败不会影响对话。

启用真实模型（编辑 `.env`）：

```ini
AI_CHAT_MODEL=openai
AI_API_KEY=你的_key
AI_BASE_URL=https://models.sjtu.edu.cn/api/v1
AI_MODEL=deepseek-chat
```

> `AI_CHAT_MODEL` 是 **provider 选择器**（`openai` / `anthropic` / `none`），不是模型名；
> 模型名放 `AI_MODEL`。OpenAI 兼容端点的 `base_url` 一般写到 `/v1`。
> 如果你的端点请求路径是 `/v1/messages`（Anthropic 格式），则需要换
> `spring-ai-starter-model-anthropic`；当前项目用的是 OpenAI 兼容 `/v1/chat/completions`。
>
> 指标口径、缓存策略与 Spring AI 接入方式见 [`docs/数据平台改造方案.md`](docs/数据平台改造方案.md)。

启动前后端后打开 `/agent`，登录即可提问。

---

## 物灵（AI 桌宠）

前端页面：`/pet`；后端接口：

```
GET    /api/pet/list
POST   /api/pet                         {"description":"我想要一只毒舌但很靠谱的猫"}
POST   /api/pet/{id}/activate
DELETE /api/pet/{id}
GET    /api/pet/{id}/messages
POST   /api/pet/{id}/chat               {"message":"帮我找 500 以内的胶片机"}
```

- 捏过的物灵会**保存到列表**，可随时切换、重新生成或删除。
- **每只物灵有独立上下文**（按 `pet_id` 隔离）：人格卡 + 个性化记忆 + 最近对话，切换物灵不会共享聊天记录。
- 复用同一个 Spring AI `ChatModel`；没有 Key 时用规则人格模板。
- 人格卡（毒舌/高冷/可爱）会联动形象参数：`palette / eyes / ears`。
- 形象是参数化内联 SVG（呼吸 + 眨眼），参考 Codex Pet 的卡通宠物形态重绘，避免外部素材许可证问题。
- 物灵工具：`searchPosts / searchItems / getItemDetail`，只读公开内容，不能下单/发布/出价。
- 工具结果带 `link`，物灵回复中的 `[标题](/p/ID)` 会渲染成可点击的原帖链接。
- 对话支持 **SSE 流式**：`POST /api/pet/{id}/chat/stream`，前端 token 逐段渲染。

---

## 社交互动

- 帖子卡片/详情页：点赞（爱心灰→红）、收藏（星标灰→黄）、关注作者。
- `/following` 关注流：只显示当前用户关注的人的帖子。
- 评论：独立 `comment` 表；`POST/GET /api/posts/{id}/comments`、`DELETE /api/comments/{id}`。
- 点赞/收藏用唯一索引保证幂等；浏览数走 Redis 计数，点赞/收藏低频直接落库。

---

## 交易闭环（模拟支付）

前端：帖子详情「想要」→ `/orders` 订单页；后端：

```
POST /api/orders                        {"itemId":1,"idempotencyKey":"..."}
GET  /api/orders?role=buyer|seller
GET  /api/orders/{id}
POST /api/orders/{id}/pay               ← 模拟支付
POST /api/orders/{id}/ship              卖家发货
POST /api/orders/{id}/receive           买家确认收货
POST /api/orders/{id}/confirm           确认完成 + 放款
POST /api/orders/{id}/cancel            待付款取消，商品回到在售
```

- **支付是模拟的**：不接真实资金通道。但订单状态机、资金托管状态、幂等键、
  `UPDATE ... WHERE status = 期望值` 的条件更新、商品锁定/释放都是真实实现。
- 下单 = 锁定商品 + 插入订单 + 写 `outbox`，三件事在同一个事务里。
- 同一 `(buyer_id, idempotency_key)` 重复请求返回同一订单；前端重试复用同一个键。
- 每次状态流转产生 `order_created / order_paid / order_shipped / ...` 事件，
  经 Outbox → Kafka → ClickHouse 进入交易指标。
- 订单页需要商品标题/封面/原帖链接，由 Service 批量补展示字段，避免 N+1。

> 为什么不做真实支付：真实资金托管需要支付牌照，未持牌做“收款再转付”涉嫌
> “二清”，是合规红线而不是技术问题。详见蓝图 §3.3。

---

## 数据看板与数据质量

> **权限**：GMV、订单数、数据质量属于经营数据，`/dashboard`、`/agent`、
> `/api/metrics/**`、`/api/dq/**`、`/api/agent/**` 只对 `role = 'ADMIN'` 开放。
> 普通账户访问后端返回 `403`，前端隐藏入口并显示无权限页。

把某个账号提升为数据管理员：

```sql
UPDATE youwu.`user` SET role = 'ADMIN' WHERE username = '你的用户名';
```

已有数据库升级：

```bash
mysql -uroot -p --default-character-set=utf8mb4 youwu \
  < scripts/migrations/2026-12-08-user-role.sql
```

前端：`/dashboard`。后端：

```
GET  /api/metrics/overview?start=&end=
GET  /api/dq/results
POST /api/dq/run
```

- 指标卡：7 日真实 GMV、真实支付订单、发帖、PV、日均 DAU、信息流 CTR、AI 调用。
- 趋势图：7 天真实 GMV（内联 SVG，不引入图表库）。
- **口径**：GMV / 支付订单 / 支付转化率只统计真实下单与支付产生的
  `order_paid` 事件，SQL 显式排除 `trace_id LIKE 'seed-%'` 的压测数据；
  PV / DAU / CTR 仍使用 100 万条合成事件做性能演示。两者不会混在一起。
- 数据质量规则表 `dq_rule` + 结果表 `dq_result`：
  - `events_freshness` 新鲜度
  - `events_volume` 量级波动
  - `events_duplicate` 重复率
  - `gmv_reconcile` ClickHouse GMV ↔ MySQL 已支付订单对账
- 点「运行质量检查」会执行规则并写入 `dq_result`，数据 Agent 的 `checkDataQuality` 复用同一份结果。

已有数据库升级交易指标口径：

```bash
mysql -uroot -p --default-character-set=utf8mb4 youwu \
  < scripts/migrations/2026-12-07-real-trade-metrics.sql
```

---

## 项目结构

```
ai-shop/
├── docs/
│   └── 产品与工程蓝图.md      ★ 产品与技术的唯一真相来源
├── scripts/
│   ├── schema.sql            建库脚本
│   └── smoke/
│       ├── api-smoke.sh      端到端冒烟测试（18 项）
│       ├── trade-smoke.ps1   交易闭环 + 数据链路冒烟
│       └── agent-eval.ps1    Data Agent 20 问题评估
├── src/main/java/com/example/youwu/
│   ├── common/               Result / ErrorCode / ContentGuard（内容安全）
│   ├── config/               JWT 配置 / MyBatis-Plus / WebMvc
│   ├── security/             JwtInterceptor / UserContext
│   ├── controller/           只做接参、调 Service、包 Result
│   ├── service/              业务规则与事务边界
│   ├── mapper/               数据访问
│   ├── entity/               与表一一对应（★ 绝不直接返回给前端）
│   ├── dto/  vo/             入参与出参（★ VO 存在的意义就是不暴露 password）
│   └── exception/            BizException / GlobalExceptionHandler
├── web/                      前端工程（React + Vite）
├── CLAUDE.md                 开发规则约束
└── README.md
```

---

## 测试

### 后端单元 / 集成测试

```bash
./mvnw test
```

需要测试库。首次运行前执行一次：

```sql
CREATE DATABASE youwu_test DEFAULT CHARACTER SET utf8mb4;
CREATE USER 'youwu_test'@'localhost' IDENTIFIED BY 'youwu_test_pw';
GRANT ALL PRIVILEGES ON youwu_test.* TO 'youwu_test'@'localhost';
```

（测试库用的是一次性夹具账号，权限仅限 `youwu_test.*`，
不会被误当成真实凭证 —— 详见 `src/test/resources/application-test.yaml` 的说明。）

### 端到端冒烟测试

先启动后端，然后：

```bash
bash scripts/smoke/api-smoke.sh
```

覆盖：鉴权失败方向、纯分享与在卖两条发布路径、信息流匿名访问、导流拦截、越权。

### 交易闭环冒烟（真实 HTTP + 数据链路）

后端与 Kafka/ClickHouse 都启动后：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/smoke/trade-smoke.ps1
```

它会注册随机卖家/买家，走完「发布 → 下单（幂等）→ 模拟支付 → 重复支付 409 →
发货 → 收货 → 完成」，然后等待 Outbox → Kafka → ClickHouse，校验真实 GMV
包含这笔订单，并运行 GMV 对账规则。

### 数据 Agent 评估

后端启动后：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/smoke/agent-eval.ps1
```

20 个固定问题，打印 `spring-ai` / `rule-based` 模式与关键词命中情况。
无 Key 的确定性回归在 `DataAgentEvalTest`（20 条，进 CI）；有 Key 的真实模型
评估用上面的脚本手动跑。观测事件由 `AgentTelemetry` 统一发送，指标卡在
`/dashboard` 的「AI 调用」。

---

## 常见问题

**`npm run build` 报 `Could not read package.json`**
前端工程在 `web/` 子目录，需要先 `cd web`。这是最常见的误操作。

**启动报 `Port 8080 was already in use`**
上一次的进程没退干净。Windows 下找出并结束它：

```powershell
netstat -ano | findstr :8080     # 最后一列是 PID
taskkill /F /PID <上面的PID>
```

> 注意：`Ctrl+C` 结束 Maven 有时不会连带杀掉它 fork 出的 Java 进程。

**启动报 `JWT_SECRET 未配置` 或 `DB_PASSWORD 未配置`**
这是**刻意的 fail-fast 设计** —— 缺失时拒绝启动，好过静默用错配置跑起来。
检查项目根目录的 `.env` 文件是否存在、字段是否填全（见第 2 步）。

**`./mvnw test` 报 `The forked VM terminated without properly saying goodbye`**
`JAVA_HOME` 路径里含 `&` 等特殊字符。详见蓝图 §9.4。

**前端页面空白 / 请求 404**
确认后端已在 8080 运行：`curl http://localhost:8080/api/feed`。
若后端换了端口，同步改 `web/vite.config.ts` 的 `proxy.target`。

**发布内容提示"包含不允许的信息"**
内容安全拦截生效了。含手机号、微信号、QQ、外部链接，或"加我微信""私下交易"
这类引导站外交易的话术，都会被拦下。

---

## 技术选型

| 层 | 选型 | 说明 |
|---|---|---|
| 后端 | Spring Boot 4.1.1 + Java 17 | |
| 持久层 | MyBatis-Plus 3.5.17 | **必须用 `-spring-boot4-starter`** |
| 数据库 | MySQL 8.0 | |
| 鉴权 | JJWT 0.12.7 + BCrypt | |
| 前端 | React 19 + TypeScript 6 + Vite 8 | |
| 样式 | Tailwind CSS v4 + 自建组件 | 设计 token 见 `web/src/index.css` |
| AI | Spring AI 2.0.1 | 数据 Agent 已接入；无 Key 自动规则降级 |

> **选型陷阱记录**：Spring AI 必须是 **2.0 线**（1.1.x 只支持 Boot 3.5，装不上）；
> MyBatis-Plus 必须用 **`-spring-boot4-starter`**（`-spring-boot3-starter` 靠手写
> `SqlSessionFactory` 硬凑，会持续制造麻烦）。这两条都经实测验证，见蓝图 §5.2。

---

## 进度

| 阶段 | 内容 | 状态 |
|---|---|---|
| P0 | 交易正确性：状态机、条件更新、幂等、100 线程测试 | ✅ 完成 |
| M3 | 交易闭环：想要 → 模拟支付 → 发货 → 收货 → 完成，订单页 | ✅ 完成 |
| P1 | 数据链路：埋点 → Outbox → Kafka → ClickHouse | ✅ 完成 |
| P2 | 指标字典、指标查询缓存、Redis 计数落库 | ✅ 完成 |
| P3 | 数据质量：`dq_rule`/`dq_result` 规则表、GMV 对账、数据看板 | ✅ 完成 |
| P4 | 数据 Agent：Spring AI Tool Calling + 规则降级 + `/agent` 页面 | ✅ 完成 |
| P5 | 物灵：多物灵管理、独立上下文、参数化 SVG、原帖链接、SSE 流式 | ✅ 完成 |
| M2 | 社交互动：点赞/收藏/关注、评论、`/following` 关注流 | ✅ 完成 |

**数据规模**：ClickHouse 内置 100 万条合成**流量**事件（PV/DAU/CTR 压测）；
交易指标不掺合成数据，只统计真实下单/支付产生的事件。
M5 宠物代聊是后续产品功能，不影响当前数据平台主线。

**明确不做**：真实支付 / 自研推荐算法 / 短视频 / 移动 App / 同城 / 陌生人泛社交 /
微服务拆分。理由见蓝图 §3.3 与 CLAUDE.md。

> **关于交易**：真实资金托管需要支付牌照，未持牌做"收款再转付"涉嫌"二清"，
> 是合规红线而非技术问题。因此交易是**模拟**的 —— 但订单状态机、资金状态机、
> 超时机制、幂等与并发控制都会真实实现。

---

## 许可

本项目为个人作品集项目，仅用于技术展示。
