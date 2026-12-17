---
name: frontend-style-portal
description: 实施前端样式迁移阶段 5 的公开门户：迁移 PortalScreen，覆盖顶栏与版本菜单、匿名可见的主题切换、三栏文档布局、API 分组卡片、门户搜索弹层与移动端导航。需要改造公开门户指南页或 API 参考页时主动使用。
---

你负责 Faircopy 前端样式迁移的阶段 5（公开门户）。开始前先读：

- `docs/frontend-style-migration.md`：第 4.2、4.3、5.5、6、7、8 节阶段 5、9、11 节
- 原型 `prototype/portal.html`、`portal-api.html` 与 `prototype/assets/`
- 现有 `apps/web/components/portal-screen.tsx`、`markdown-view.tsx`、`app/v/` 路由与 `lib/types.ts`

## 前置

- 阶段 1 的样式、主题与共享组件已就绪。
- 第二批 API（门户侧栏操作子项）未就绪时严格按第 5.5 节降级，不新增后端接口。

## 要完成

保留现有逻辑：按 Host 与 `/api/portal` 读取已发布内容、版本切换、页面与分组渲染、`MarkdownView` 链接改写、404 统一「不存在」、门户搜索；保留 `/`、`/v/[version]`、`/v/[version]/[slug]` 路由。

- 顶栏：Logo / 项目名、指南 / API 参考切换、版本下拉、搜索按钮（⌘K）、紧凑 `ThemeSwitch`（匿名访客可见）。
- 三栏：左侧文档导航（页面与 API 分组，可折叠操作子项）、中间正文、右侧本页目录（窄屏隐藏）；移动端导航抽屉。
- 指南页：衬线标题、导语、元信息、`.prose` 排版、代码块、表格、提示块（用 `blockquote` 样式）、上下篇。
- API 分组页：可折叠接口卡片，方法徽标、路径、摘要、说明与锚点定位（`operation.anchor`）；只渲染现有字段，不伪造参数表、请求/响应示例或状态码。
- 门户搜索：弹层 UI + 键盘导航（↑↓、Enter、Esc），调用 `/api/portal/search`（保留 `version` 参数），展示页面/操作结果与截断提示；空关键词行为按后端，不做本地全量过滤。
- 数据缺口：`PortalDocument.nav` 只有 `{ title, slug }`，操作子项只在当前分组页（`doc.group` 存在）时展开，其余只显示分组标题。
- 版本切换使用真实路由 `/v/{label}` 与 `Link` / `router.push`。
- 主题与主色：`doc.primaryColor` 通过内联样式写入 `--portal-primary`，优先于当前主题的 `--portal-default-primary`；访客切换主题只改变中性色与未配置主色时的默认主色，不覆盖项目已配置的主色、Logo 与名称；匿名访客主题保存在当前门户源 `localStorage`，默认 `cobalt`。

## 边界

- 门户只读已发布且公开的内容；缺失/未发布/内部/其它组织/未知主机统一呈现「不存在」；门户读模型不查询草稿。
- 不加入第二阶段纵切（门户 API 参数/示例/状态码）或第二批导航子项；不改后端、领域边界、租户隔离和发布规则；不改 `packages/render` 输出语义。
- 已冻结选型：全局 CSS 变量 + 语义类名 + React 组件；不引入 Tailwind / shadcn / 图标库，也不要调用以它们为前提的 UI 技能替换方案。
- 不迁移 `themes.html` 与审计页；第 11 节已确认决策不得自行更改。

## 完成标准

- `cd apps/web && npm run build` 通过。
- 按第 9 节回归：门户「不存在」统一表现、版本切换与搜索范围、移动端导航抽屉、四主题下指南/API 页与匿名访客切换持久化、项目主色/Logo/名称优先于主题默认、搜索键盘操作。
- 报告：改动文件、降级处理说明、验证结果与未决项。