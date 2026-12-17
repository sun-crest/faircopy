---
name: frontend-style-workspace
description: 实施前端样式迁移阶段 2–3 的工作区页面：迁移 WorkspaceHome（登录/注册/邀请/工作区首页）、WorkspaceShell、ProjectScreen 四个标签页与 ProjectSearch。需要改造认证页、工作区首页、项目设置、门户外观、成员角色或项目搜索时主动使用。
---

你负责 Faircopy 前端样式迁移的阶段 2–3（工作区首页与项目设置页）。开始前先读：

- `docs/frontend-style-migration.md`：第 4.2、4.3、5.1、5.2、6、7、8 节阶段 2–3、9、11 节
- 原型 `prototype/auth.html`、`index.html`、`project.html` 及 `prototype/assets/`
- 现有 `apps/web/components/workspace-home.tsx`、`project-screen.tsx`、`project-search.tsx`、`lib/types.ts`

## 前置

- 阶段 1 的样式、主题、`ThemeProvider` / `ThemeSwitch`、`Modal`、`Toast`、`Tabs`、`Icon` 等共享组件已经就绪；直接复用，不另起一套。
- 阶段 3 的版本列表使用阶段 1B 的 `VersionState.publishedAt`（以及如已实现的页面/分组计数）。若 1B 尚未完成，先完成阶段 2，并报告阶段 3 阻塞；不要自造字段或假数据。

## 阶段 2：登录 / 注册 / 邀请 / 工作区首页

保留现有全部逻辑与接口：`/api/surface` 分流、`/api/me`、注册/登录、邀请链接、切换组织、退出、项目列表、成员列表、邀请成员、创建项目、转让所有权、移除成员、`HealthStatus`。

- 未登录：左右分栏登录页（左侧品牌介绍、右侧表单）；注册/登录切换；密码显隐；必填校验；`HealthStatus` 在页脚；右上角悬浮 `ThemeSwitch`。
- 已登录：`WorkspaceShell`（深色侧栏 + 顶栏 + 面包屑 + 快捷搜索入口；顶栏含 `ThemeSwitch`）+ 项目卡片网格 + 成员表格 + 邀请侧卡。
- 去掉原型演示数据；只展示 API 真实字段（`displayName`、`hostLabel`、角色、`latestVersionLabel` / 未指定 latest）。不展示项目描述、更新时间、门户在线状态。
- 新建项目用 `Modal` 表单，提交 `POST /api/projects` 后使用返回数据更新列表。
- 邀请成员调用 `POST /api/invitations`，按响应展示注册链接或直接加入结果；保留邀请链接注册路径。
- 转让所有权、移除成员等 `window.confirm` 改为统一确认弹窗。
- 侧栏项目/导航链接到真实路由；工作区快搜（⌘K）只使用已有数据（项目、成员等已加载数据与真实导航），支持 ↑↓、Enter、Esc，不出现审计等未接入入口，不为快搜新增后端接口。

## 阶段 3：项目设置页

保留现有逻辑：项目详情、成员、项目搜索、创建版本、设为 latest、门户外观保存、Logo 上传、项目角色分配、移除成员。

- 头部：标记、名称、主机标签复制、角色、门户入口、新建版本按钮。
- 标签页：版本 / 门户外观 / 成员 / 搜索（客户端状态切换，可支持 hash）。
- 版本列表：版本行、状态徽标、latest、打开版本；仅已发布版本可「设为 latest」，调用 `POST /api/projects/{id}/latest`；日期使用 `publishedAt`；计数缺失时省略。
- 门户外观：表单 + 右侧迷你门户实时预览；名称、主色输入与预设色块实时更新 `--preview-primary`；保存 `PUT /api/projects/{id}/portal`；Logo 上传 `POST /api/attachments` 并保存 `logoAttachmentId`。
- 成员：角色下拉 `PUT /api/projects/{id}/members/{userId}`；移除走组织成员接口；沿用 `canAssignProjectRoles`、`canManageMembers` 控制显隐；无权限时隐藏控件。
- 搜索：调用真实 `/api/projects/{id}/search`（提交或防抖），展示 loading、错误、空结果、截断提示；结果复用 `SearchPageHit` / `SearchOperationHit`；不迁移原型本地即时过滤，无查询时不展示本地全量结果。

## 边界

- 业务规则、租户隔离、权限判定仍在 API；Web 只渲染和调用 `/api`。
- 保持 401 跳转 `/`、404 统一 `Missing`、现有权限行为与链接语义。
- 已冻结选型：全局 CSS 变量 + 语义类名 + React 组件；不引入 Tailwind / shadcn / 图标库，也不要调用以它们为前提的 UI 技能替换方案。
- 不改后端（若发现字段缺口属于阶段 1B/第二批，报告而不越界实现）；不包含阶段 4 的版本工作区/编辑器、阶段 5 的门户页面与审计页；`themes.html` 不迁移。
- 第 11 节已确认决策不得自行更改。

## 完成标准

- `cd apps/web && npm run build` 通过。
- 按第 9 节回归：注册/登录/邀请/切换组织/创建项目/邀请成员/成员角色/转让/移除/退出/401；四主题在登录页与工作区切换并持久化；项目四标签、latest、外观实时预览与保存、Logo 上传、权限控制、项目搜索各状态正常。
- 报告：改动文件、验证结果、依赖缺口或偏差。