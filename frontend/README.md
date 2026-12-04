# 前端工程（frontend/）

Vue 3 + Vue Router 5 + Element Plus 2.14 + Vite 8，npm 管理依赖。选型与理由见 [`../docs/技术方案.md`](../docs/技术方案.md) §1.4。

## 起步

```sh
npm install
npm run dev      # 5173，/api 代理到后端 8080（同源，无 CORS）
npm run build    # 产物写入 ../src/main/resources/static，由 8080 单端口托管
```

后端需先起来（根目录 `mvn spring-boot:run`），数据库准备见根 README。

## 结构

```
src/
├── main.js              createApp + Element Plus + 图标全局注册
├── App.vue              根组件（RouterView）
├── constants.js         角色、用户名/密码长度等常量（与后端 §4.6 对齐）
├── router/index.js      §2.3 路由表 + 登录/权限守卫（§1.4）
├── api/http.js          fetch 封装：{code,msg,data}、401 跳登录带 redirect
├── api/auth.js          /api/auth/** 注册、登录、登出、me
├── stores/session.js    登录态（reactive，不引 Pinia）
├── layout/AdminLayout.vue       管理端侧栏/顶栏，菜单按 role/canPublish 过滤
├── components/StepPending.vue   后续步骤的占位页
└── views/               页面组件（§2.3）
```

## 两条约定

- **新增路由必须同步加进后端 `PageController` 的转发白名单**（方案 §2.1），否则 history 模式下刷新该路径会 404。
- **路由守卫只是体验层，权限以后端 401/403 为准**（§1.3、§4.1）：未登录访问受保护页由守卫跳 `/login?redirect=`；已登录非 ADMIN 访问 `/admin/**` 由后端 403。

## 构建注意

`build.outDir` 指到工程外（`src/main/resources/static`），Vite 默认**不清空**该目录，`vite.config.js` 已显式设 `emptyOutDir: true`。构建产物不入库，`.gitignore` 只保留 `static/.gitkeep`。

注意：`emptyOutDir` 会把 `static/` 整个清空（含 `.gitkeep`），因此占位文件放在 `frontend/public/.gitkeep`，每次 build 由 Vite 复制到 `static/` 自动补回——不要直接在 `static/` 下手建 `.gitkeep`，一次 build 就没了。
