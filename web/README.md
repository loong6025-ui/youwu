# 有物 · 前端

React 19 + TypeScript + Vite 8 + Tailwind CSS v4。

## 开发

```bash
npm install
npm run dev     # http://localhost:5173
```

开发服务器把 `/api` 代理到 `http://localhost:8080`（见 `vite.config.ts`），
所以浏览器看到的是同源请求，**后端不需要开 CORS**。

启动前端之前请先确保后端已运行：

```bash
# 在仓库根目录
./mvnw spring-boot:run
```

## 构建

```bash
npm run build   # tsc -b && vite build
npm run preview # 本地预览构建产物 → http://localhost:4173
```

> `preview` 与 `dev` 共用同一份 `/api` 代理配置（见 `vite.config.ts`）。
> Vite 的代理**只在 dev server 生效**，`preview` 必须单独配置 ——
> 否则构建产物里所有接口都会 404。这一点已经踩过，配置已补上。

## 目录

```
src/
├── components/
│   ├── ui/           基础组件（Button / Input / Switch / Badge / Avatar / Skeleton）
│   ├── PostCard.tsx  ★ 信息流卡片 —— 纯分享与在卖两种形态共用同一骨架
│   ├── WaterfallGrid.tsx  双列瀑布流 + 触底加载
│   └── NavBar.tsx    左侧图标导航（桌面）/ 底部 tab（移动）
├── pages/
│   ├── FeedPage.tsx        发现流
│   ├── PostDetailPage.tsx  帖子详情（含交易区块）
│   ├── PublishPage.tsx     ★ 发布页 —— 核心的「要卖吗？」开关
│   └── LoginPage.tsx       登录 / 注册
├── lib/
│   ├── api.ts        fetch 封装、令牌管理、错误码映射
│   └── utils.ts      cn() / 相对时间 / 价格与计数格式化
├── store/auth.ts     zustand 鉴权状态
├── types/index.ts    与后端 DTO/VO 对应的类型
└── index.css         设计系统（Tailwind v4 @theme）
```

## 设计系统

设计 token 定义在 `src/index.css` 的 `@theme` 块中，三条纪律：

1. **珊瑚色只用于交易动作**（想要 / 下单 / 付款），一屏不超过 2 处。
   它是给用户的潜意识信号：看到珊瑚色 = 要花钱了。
2. **优先用边框而非阴影**分隔 —— 这是「简洁」的关键，也是避免
   一眼被认出是后台管理系统的核心。
3. **用 oklch 而非 hex** —— 感知均匀，调深浅色时不会偏移色相。

暗色模式用类名控制（`<html class="dark">`），不跟随系统设置，
用户可以自己决定。

## 已知取舍

- **令牌存在 localStorage**，代价是 XSS 可读取。更安全的 httpOnly Cookie
  方案需要后端配套 CSRF 防护，属于后续改进项。详见 `src/lib/api.ts` 的注释。
- **瀑布流用 CSS 多列布局**，阅读顺序是纵向填充，与数据顺序不完全一致。
  这是瀑布流的通行做法。
- **图片上传尚未接入**，UI 已就位但点击会提示，避免留下假的上传路径。
