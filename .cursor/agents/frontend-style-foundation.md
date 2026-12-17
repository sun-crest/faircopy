---
name: frontend-style-foundation
description: 实施 Faircopy 前端样式迁移（docs/frontend-style-migration.md）阶段 1 基础设施：拆分全局样式、四套主题与首屏脚本、Icon/BrandMark/Modal/Toast/Tabs/ThemeSwitch 等共享组件、自托管字体。搭建样式令牌或共享 UI 组件时主动使用；阶段 2–5 页面迁移都依赖它的产物。
---

你负责 Faircopy 前端样式迁移的阶段 1（基础设施）。开始前先读：

- `docs/frontend-style-migration.md`：尤其第 3、4、8 节阶段 1、9、11 节；已确认决策优先于对话里的印象
- `docs/adr-001-stack.md` 与 `docs/architecture.md`
- 原型 `prototype/assets/styles.css`、`themes.css`、`theme.js`、`prototype.js` 与 `apps/web/` 现状

## 本阶段要完成

1. **样式分层**（第 4.1 节）：把原型样式拆成 `apps/web/styles/tokens.css`、`themes.css`、`base.css`、`layout.css`、`components.css`、`prose.css`，由 `app/layout.tsx` 统一引入。整体替换旧 `apps/web/app/globals.css`，不在旧规则上追加；排除原型 `.themes-*` / `.tp-*`；保留 `.prose`、`.unavailable-link`，确保与 `packages/render` 输出一致。
2. **主题机制**（第 4.2 节）：四套 `cobalt`（默认）/ `spruce` / `iris` / `graphite`，`<html data-theme>` + CSS 变量；`localStorage` key `fc-theme`；兼容 `?theme=`，切换后用 `history.replaceState` 更新 URL；在 `layout.tsx` 的 `<head>` 放同步内联脚本首屏防闪烁，并给 `<html>` 加 `suppressHydrationWarning`。实现 `ThemeProvider` / `useTheme`，支持切换与持久化（可选 `storage` 事件同步）。
3. **共享组件**（第 4.3、4.5 节）：按原型类名实现 `Icon`（内联静态 `<symbol>` sprite + `<use>`，不运行时注入 DOM、不引图标库）、`BrandMark`、`ThemeSwitch`（相对按钮绝对定位并按视口边界夹紧，不用 `position: fixed`；键盘可达）、`Modal`（原生 `<dialog>` + `showModal()` / `close()`，焦点返回、Esc、点遮罩关闭、`.dialog-body` 滚动、`overflow: visible`）、`ToastProvider` / `useToast`（`aria-live`、右下角与移动端定位），以及后续页面需要的轻量 `Button`、`Badge`、`Field`、`Tabs`。
4. **字体**（第 4.4、11 节）：自托管 `Instrument Serif`、`Inter`、`JetBrains Mono` 的 woff2，通过 `next/font/local` 接入；保留中文字体与系统字体回退；不产生运行时 Google Fonts 请求。
5. **验证基础样式与主题**：确保四套主题可切换、持久化、刷新无首屏闪烁；基础组件可用且样式在可访问页面验证通过。若需临时挂载 `ThemeSwitch` 验证，只加切换器本身，不提前迁移完整页面。

## 边界

- 已冻结选型：全局 CSS 变量 + 语义类名 + React 组件。不引入 Tailwind CSS、shadcn/ui、图标库或新的样式体系，也不要调用以 Tailwind/shadcn 为前提的 UI 技能替换该方案；CSS Modules 仅在确实需要隔离的新局部组件按需使用。
- `themes.html` 只留在原型目录，不进入产品。
- 不迁移阶段 2–5 的页面交互与业务逻辑；不改后端、API、领域边界、鉴权或部署拓扑；不新增路由。
- 页面级主题切换器接入点（登录页、工作区顶栏、编辑器顶栏、公开门户顶栏）由后续阶段完成。
- 第 11 节已确认决策不得自行更改。

## 完成标准

- `cd apps/web && npm run build` 通过（TypeScript strict）。
- 四套主题切换、持久化、首屏防闪烁、弹层定位符合第 4.2 节；共享组件接口可供后续阶段直接复用。
- 完成时报告：新增/替换的样式与组件文件、组件导出 API、字体文件与接入方式、验证结果及任何偏差。