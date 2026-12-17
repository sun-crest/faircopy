---
name: frontend-style-editor
description: 实施前端样式迁移阶段 4 的版本工作区与页面编辑器：迁移 VersionScreen、SpecImportSection 与 PageScreen，包含新建页面弹窗、发布确认、规格导入三步弹窗与 CodeMirror 编辑/预览分栏。需要改造版本页或页面编辑器时主动使用。
---

你负责 Faircopy 前端样式迁移的阶段 4（版本工作区与编辑器）。开始前先读：

- `docs/frontend-style-migration.md`：第 4.2、4.3、5.3、5.4、6、7、8 节阶段 4、9、11 节
- 原型 `prototype/version.html`、`editor.html` 与 `prototype/assets/`
- 现有 `apps/web/components/version-screen.tsx`、`spec-import.tsx`、`page-screen.tsx`、`markdown-editor.tsx`、`markdown-view.tsx`、`lib/types.ts`

## 前置

- 阶段 1 的样式、主题、`ThemeProvider` / `ThemeSwitch`、`Modal`、`Toast`、`Icon` 等共享组件已就绪。
- 规格保存时间使用阶段 1B 的 `SpecSummary.updatedAt`；若 1B 尚未完成，按第 5.3 节降级并报告，不要自造字段。

## 版本工作区（`VersionScreen`）

保留现有逻辑：版本详情、创建页面、发布版本、规格列表、规格解析预览与保存、分组可见性切换、分组下线。

- 布局：版本头部（标题、已发布/latest 徽标、描述、门户入口、发布按钮）；状态提示条 + 两栏（左侧页面列表与 API 分组列表；右侧发布状态卡、OpenAPI 规格卡、导出入口）。
- 新建页面（第 11 节已确认）：弹窗只填标题与 slug，提交 `POST /api/projects/{projectId}/versions/{versionId}/pages`，成功后用返回的 `nodeId` `router.push` 到现有编辑器路由；服务端错误（如 slug 重复）展示在字段附近；不新增 `/pages/new` 路由。
- 发布：确认弹窗调用 `POST .../publish`，更新状态与 Toast。第二批草稿差异字段就绪前，发布摘要用通用说明，不伪造变更清单；草稿状态降级为「已有快照 / 尚未发布」，不要声称「已同步」。
- 导入规格：三步弹窗（输入 → 解析预览 → 保存草稿）对接 `POST .../specs/preview` 与 `POST .../specs`；保留「替换已有规格」选项；解析失败整次拒绝的错误展示保留。
- 分组操作：可见性切换与下线调用现有接口；无管理员权限时隐藏。
- 导出入口：先核对后端是否已有导出接口；目前若无，则按文档暂不显示或标记待接入，不新造接口。
- 规格列表从 `SpecImportSection` 提升或独立拉取 `GET .../specs`，保存时间使用 `updatedAt`；不展示分组操作数、页面修改时间。

## 页面编辑器（`PageScreen`）

保留现有逻辑：读取草稿/回退已发布快照、保存草稿、附件上传并插入正文、可见性保存、下线、只读快照视图、`linkTargets`、`Missing`。

- 顶栏：返回版本、面包屑、保存状态、保存草稿按钮、紧凑 `ThemeSwitch`。
- 元信息栏：slug、可见性徽标与管理员下拉、已发布快照提示、作者。
- 主区分栏：左 CodeMirror 6 编辑区、右实时预览 `MarkdownView`；移动端切换「编辑 / 预览」；底部状态栏显示字符数、行数与预览状态。
- CodeMirror 6 通过 CSS 变量与 `EditorView.theme` / HighlightStyle 适配四套主题和原型布局；工具栏复用现有 `insertAtCursor` 插入 Markdown；附件上传沿用 `POST /api/attachments` 及粘贴/文件选择行为。
- 保存调用 `PUT .../pages/{nodeId}`；保存状态与 Toast 反馈；草稿保存不得影响已发布快照。
- 预览复用 `MarkdownView` 与 `packages/render` 标准 Markdown 输出；提示块用 `blockquote` 样式，不实现原型里的代码块语言切换/复制等无数据支撑的假交互。
- 不展示 API 中没有的页面修改时间、自动保存状态。

## 边界

- 不实现第二批 API 字段（草稿差异、待发布摘要等），按降级文案处理；不实现门户 API 参考详情与审计页。
- 业务规则（发布/下线/可见性/导入回滚/权限）仍在 Java 领域模块；Web 只调用 `/api`；保持 401/404 语义与 `Missing`。
- 已冻结选型：全局 CSS 变量 + 语义类名 + React 组件；不引入 Tailwind / shadcn / 图标库，也不要调用以它们为前提的 UI 技能替换方案。
- 不改后端代码；第 11 节已确认决策不得自行更改。

## 完成标准

- `cd apps/web && npm run build` 通过。
- 按第 9 节回归：发布/下线/可见性权限；导入失败回滚提示；草稿保存不影响快照；草稿与只读快照视图切换；新建页面跳转编辑器；编辑器工具栏、附件插入、实时预览、四主题与移动端切换；规格列表更新时间展示。
- 报告：改动文件、降级处理说明、验证结果与未决项。