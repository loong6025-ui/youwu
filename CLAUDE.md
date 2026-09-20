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

**当前已知违规（M0 必须修复）**：
- `src/main/resources/application.yaml:9` — 数据库密码明文
- `src/main/java/com/example/aishop/utils/JwtUtil.java:14` — JWT 密钥硬编码在源码
- `.gitignore` — 未忽略任何配置文件

> 该仓库目前**还没有任何提交**，密钥只在暂存区。首次提交前修掉即可，无需改写历史。

### 2. 数据与权限

- ❌ **绝不**把 `entity` 直接作为接口返回值 —— 必须转 `VO`
  - 当前 `User` 实体含 `password` 字段，直接返回就是 BCrypt 哈希泄露
- ❌ **绝不**接受来自大模型的 `userId` 参数 —— 一律从 `UserContext` 取
- ✅ 所有按 ID 的查询，SQL 里**必须**带 `AND user_id = #{currentUserId}`
  - 不要"先查出来再在 Java 里比对"，那样容易漏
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
| 数据库 | MySQL 8.0 + Redis 7 | |
| 前端 | React 19 + TS + Vite | |
| 样式 | Tailwind CSS v4 + **shadcn/ui** | ⚠️ 不要引入 Element Plus 类组件库，那是后台管理系统长相 |
| 动效 | Magic UI / Aceternity UI | 选择性引入，只用于展示性位置 |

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

### 遇到不确定时

- 涉及安全、支付、权限的决策 → **停下来问**，不要猜
- 涉及技术版本/API 用法 → **先查证再写**，不要凭记忆写（Spring AI 2.0 是新东西，训练数据里的用法大概率是错的）
- 功能范围有疑问 → 回来改 `docs/产品与工程蓝图.md`，再写代码

---

## 七、当前状态

- **阶段**：M0 之前（地基加固尚未开始）
- **已有**：Spring Boot 骨架、User/Orders 实体、6 个 REST 接口、JWT/BCrypt 工具、PPT
- **待办**：见 `docs/产品与工程蓝图.md` §6.6 存量整改清单 与 §9.2 迭代计划
- **包名**：建议 M0 一并从 `com.example.aishop` 改为 `com.example.youwu`（越早越省事）
