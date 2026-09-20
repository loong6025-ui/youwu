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

### 3. 启动后端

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

### 4. 启动前端

```bash
cd web          # ★ 前端工程在 web/ 子目录，必须先 cd 进去
npm install     # 首次运行需要
npm run dev
```

打开 **http://localhost:5173**。

### 5. 看效果

1. 右上角（左侧导航底部）点登录图标 → 切到「注册」→ 注册一个账号
2. 点左侧导航的 **＋** 进入发布页
3. 填个标题 → **直接发布** → 得到一条纯分享帖
4. 再发一条 → **打开「要卖吗？」开关** → 填价格 → 发布 → 得到一件在卖的闲置
5. 回到首页，两种内容混在同一条瀑布流里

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

## 项目结构

```
ai-shop/
├── docs/
│   └── 产品与工程蓝图.md      ★ 产品与技术的唯一真相来源
├── scripts/
│   ├── schema.sql            建库脚本
│   └── smoke/api-smoke.sh    端到端冒烟测试（18 项）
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
| AI | Spring AI 2.0.1 | 已接入依赖，物灵模块 M4 实现 |

> **选型陷阱记录**：Spring AI 必须是 **2.0 线**（1.1.x 只支持 Boot 3.5，装不上）；
> MyBatis-Plus 必须用 **`-spring-boot4-starter`**（`-spring-boot3-starter` 靠手写
> `SqlSessionFactory` 硬凑，会持续制造麻烦）。这两条都经实测验证，见蓝图 §5.2。

---

## 进度

| 阶段 | 内容 | 状态 |
|---|---|---|
| M0 | 地基加固：安全整改、依赖升级、分层骨架 | ✅ 完成 |
| M1 | 内容基座：发布（卖/不卖开关）、双列信息流、帖子详情 | ✅ 完成 |
| M2 | 社交关系：点赞 / 收藏 / 评论 / 关注 / 通知 / 个人主页 | ⏳ 下一步 |
| M3 | 交易闭环：订单状态机、模拟托管、议价、超时任务 | |
| M4 | 物灵 MVP：形象生成、性格生成、流式对话、站内搜索 | |
| M5 | 物灵进阶：宠物代聊（agent-to-agent）、卖家助理 | |
| M6 | 打磨交付：测试补齐、Docker、文档 | |

**明确不做**：真实支付 / 自研推荐算法 / 短视频 / 移动 App / 同城 / 陌生人泛社交 /
微服务拆分。理由见蓝图 §3.3 与 CLAUDE.md。

> **关于交易**：真实资金托管需要支付牌照，未持牌做"收款再转付"涉嫌"二清"，
> 是合规红线而非技术问题。因此交易是**模拟**的 —— 但订单状态机、资金状态机、
> 超时机制、幂等与并发控制都会真实实现。

---

## 许可

本项目为个人作品集项目，仅用于技术展示。
