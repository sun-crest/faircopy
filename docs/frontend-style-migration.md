# 前端样式迁移方案：原型 → Next.js

状态：已确认。日期：2026-12-17（决策确认）。
原型来源：`prototype/`。目标代码：`apps/web/`。

## 1. 结论

- **可行。** 迁移以 Web 渲染层为主（样式、布局、组件结构、客户端交互），并同步补充第一批低风险 API 只读字段；不改领域边界、鉴权形状或部署拓扑。现有路由与页面入口全部保留。
- **样式技术选型：沿用原型的「全局 CSS 变量 + 语义类名 + React 组件」方案。**
  - 不引入 Tailwind CSS。
  - 不引入 shadcn/ui；如果后续确有菜单/弹层无障碍需求，再单独评估 Radix UI 原语。
  - CSS Modules 不整体迁移；仅在局部组件确实需要隔离时按需使用。
- **主题机制：** 四套配色通过 `<html data-theme>` + CSS 变量实现，默认 `cobalt`，切换即时生效并保存在浏览器 `localStorage`；不需要后端改动。登录页、工作区、编辑器与**公开门户**都显示主题切换器。
- **API 缺口按批次处理：** 第一批小接口改动随样式迁移同步补齐；草稿差异、门户侧栏操作子项放第二批；门户 API 参考详情与审计页作为独立纵切后置。详见第 7 节与第 11 节。
- **已确认决策：** 公开门户展示主题切换器；新建页面采用「弹窗填标题 + slug → 进入编辑器」；字体自托管；`themes.html` 只留在原型目录。完整决策见第 11 节。

## 2. 现状盘点

### 2.1 现有前端

| 项 | 现状 |
| --- | --- |
| 框架 | Next.js 16（App Router）、React 19、TypeScript strict |
| 路由 | `/`（工作区首页 / 门户首页，按 `/api/surface` 分流）、`/projects/[projectId]`、`/projects/[projectId]/versions/[versionId]`、`/projects/[projectId]/versions/[versionId]/pages/[pageId]`、`/v/[version]`、`/v/[version]/[slug]` |
| 样式 | 单一全局 `apps/web/app/globals.css`（210 行），无 Tailwind / shadcn / CSS Modules |
| 编辑器 | CodeMirror 6（架构 ADR 已锁定），Markdown 渲染使用 `packages/render` |
| 数据访问 | 页面均为 `"use client"`，直接 `fetch("/api/...")`；类型集中在 `apps/web/lib/types.ts` |
| 组件 | `WorkspaceHome`、`ProjectScreen`、`VersionScreen`、`PageScreen`、`PortalScreen`、`ProjectSearch`、`SpecImportSection`、`MarkdownEditor`、`MarkdownView` |
| 构建与部署 | `deploy/web.Dockerfile` 执行 `npm ci && npm run build`，`next start` 运行；Caddy 仅做反向代理，无 CSP 头 |
| 测试 | 前端无单测/端到端测试；仅 `packages/render` 有 Node 测试 |

### 2.2 原型资源

| 文件 | 内容 |
| --- | --- |
| `prototype/assets/styles.css` | 约 5.5k 行，设计令牌 + 全部组件样式 |
| `prototype/assets/themes.css` | 约 380 行，四套主题的 CSS 变量覆盖 |
| `prototype/assets/theme.js` | 主题读取与切换（`?theme=` 优先，其次 `localStorage`） |
| `prototype/assets/prototype.js` | 图标 sprite 注入、对话框、下拉、标签页、搜索弹层、Toast 等原型交互 |
| `prototype/*.html` | 9 个静态页面 |

### 2.3 原型与现有页面映射

| 原型 | 现有路由 | 现有组件 | 迁移难度 |
| --- | --- | --- | --- |
| `auth.html` + `index.html` | `/` | `WorkspaceHome` | 低 |
| `project.html` | `/projects/[projectId]` | `ProjectScreen` + `ProjectSearch` | 中 |
| `version.html` | `/projects/[projectId]/versions/[versionId]` | `VersionScreen` + `SpecImportSection` | 中高 |
| `editor.html` | `.../versions/[versionId]/pages/[pageId]` | `PageScreen` + `MarkdownEditor` + `MarkdownView` | 中高 |
| `portal.html` / `portal-api.html` | `/`（门户主机）、`/v/[version]`、`/v/[version]/[slug]` | `PortalScreen` | 中高 |
| `audit.html` | 无对应页面 | 无 | 依赖后端接口 |
| `themes.html` | 无对应页面（仅设计参考） | — | 不进入产品 |

## 3. 技术选型分析

### 3.1 推荐：全局 CSS 变量 + 语义类名 + React 组件

- 原型已是一套完整的语义化设计系统；直接迁移 CSS 与类名，还原度最高、改动面最小。
- 四套主题天然适配 CSS 变量，切换只需修改根元素 `data-theme`，零运行时样式成本。
- 不新增依赖，不改 `package.json`、PostCSS、Docker 构建。
- `.prose`（Markdown 渲染输出）和 CodeMirror 样式作为全局样式处理，避免与工具类体系冲突。

### 3.2 不推荐引入 Tailwind CSS

优点：适合页面持续高速增长、多人协作、希望避免维护 CSS 文件的团队。

放到本项目的问题：

- 原型已有约 5.5k 行完整组件样式；迁移到 Tailwind 意味着重写为大量原子类，或形成 Tailwind 与自定义 CSS 两套体系并存。
- 原型大量依赖 CSS 变量、`color-mix()`、`:has()`、多主题覆盖和复杂后代选择器（`.prose`、`.portal-nav`、`.endpoint` 等）；Tailwind 虽可表达，但会大量回退到任意值或自定义 CSS。
- Tailwind 的 preflight 会重置全局元素样式，与 Markdown `.prose`、CodeMirror 6 需要额外协调。
- 本项目页面数量有限、视觉已定型，语义类更利于保持设计一致性。

若团队坚持使用：可选 Tailwind v4，保留 `themes.css` 的 CSS 变量作为令牌源，只用于新增组件，不整体重写原型样式。

### 3.3 不推荐引入 shadcn/ui

shadcn/ui 依赖 Tailwind + Radix UI + 一组工具库，采用「复制源码到仓库」的方式。

优点：

- Dialog、DropdownMenu、Tabs、Select、Toast 等交互原语的无障碍、焦点管理、键盘行为成熟。
- 后续如果大量增加表单与弹层类需求，可以节省时间。

放到本项目的问题：

- 视觉高度定制：纸张与墨色体系、四套主题、衬线标题、门户文档布局、API 端点卡片等都需要自写；shadcn 只覆盖基础组件。
- 主题体系需要重新映射：shadcn 使用自己的 `--background` / `--primary` / `--ring` 等变量与 `.dark` 约定，本原型是四套 `data-theme` + 门户 `--portal-primary`。
- 引入 Tailwind、Radix 多个包、`class-variance-authority`、`clsx`、`tailwind-merge` 等依赖与配置。
- 现有交互组件数量不多：原生 `<dialog>` 可承担模态框；主题弹层、Tabs、搜索弹层用小型 React 组件即可，原型中已验证过关键行为。

折中方案：如后续需要复杂的无障碍菜单/弹层，可以只引入 Radix primitives（不引 Tailwind、不引 shadcn 模板），用现有语义类名封装外观。

### 3.4 CSS Modules：局部按需，不整体迁移

优点：Next.js 内置、零依赖；解决类名冲突与组件样式归属；与 CSS 变量兼容。

放到本项目的问题：

- 设计令牌、四套主题、`body` 基础排版、`.prose`（Markdown 输出）、CodeMirror 样式仍然必须放在全局 CSS。
- 原型大量使用组合类名（`btn` + `btn-primary` + `btn-sm`、`badge` 变体、`content-row` 等），拆进模块会带来大量 `styles[...]` 拼接或 `:global()`。
- 全量拆分 5.5k 行样式并重写引用，机械工作量大且容易遗漏。

建议：

- 全局样式按职责分层为多个 CSS 文件引入（无需 CSS Modules）。
- 迁移时整体替换旧 `globals.css`，不在旧样式上追加。
- 新出现的、确实需要隔离的复杂局部组件，可按需使用 `*.module.css`。

### 3.5 方案对比

| 维度 | 全局 CSS + 令牌（推荐） | CSS Modules | Tailwind | shadcn/ui |
| --- | --- | --- | --- | --- |
| 与原型还原度 | 最高，直接迁移 | 高，需拆类名 | 中高，需翻译为原子类 | 中，需大量定制 |
| 改造成本 | 最低 | 中 | 高 | 高（含 Tailwind 与主题映射） |
| 新增依赖 | 无 | 无 | Tailwind / PostCSS 等 | Tailwind + Radix + 工具库 |
| 四主题切换 | 原生 CSS 变量 | 原生 CSS 变量 | 需配合 CSS 变量 / `@theme` | 需映射到 shadcn 变量约定 |
| 类名隔离 | 依赖命名规范 | 强 | 强 | 强 |
| `.prose` / CodeMirror | 直接适配 | 仍需全局样式 | preflight 有冲突风险 | 同 Tailwind |
| 无障碍原语 | 自建，需仔细实现 | 同左 | 同左 | 最强（Radix） |
| 长期扩展性 | 页面有限时足够 | 中高 | 高 | 高 |

## 4. 目标结构与基础设施

### 4.1 CSS 分层

把原型样式拆为以下全局样式文件，由 `app/layout.tsx` 统一引入（或在 `globals.css` 中 `@import`）：

| 文件 | 内容 |
| --- | --- |
| `styles/tokens.css` | 设计令牌：纸/墨/主色/语义色/侧栏/门户/代码/头像/阴影/字体/断点相关变量与 `:root` 默认值 |
| `styles/themes.css` | 四套 `[data-theme="cobalt|spruce|iris|graphite"]` 变量覆盖 |
| `styles/base.css` | reset、基础排版、按钮、徽标、表单、卡片、Tabs、Toast、对话框、主题切换器 |
| `styles/layout.css` | 工作区外壳（侧栏/顶栏/内容区）、门户三栏布局、编辑器分栏布局、响应式规则 |
| `styles/components.css` | 项目卡片、版本列表、内容列表、API 端点卡片、搜索、外观预览、导入/发布弹窗等页面组件 |
| `styles/prose.css` | Markdown 输出 `.prose`、代码块、表格、引用、`.unavailable-link` 等 |

注意：

- 保留 `.prose`、`.unavailable-link` 类名，与 `packages/render` 输出保持一致。
- 原型中的 `.themes-*`、`.tp-*` 为配色对比页专用，不进入产品样式。
- 旧 `apps/web/app/globals.css` 在迁移时由新样式替换，避免 `.portal`、`.prose`、`.card`、`.tabs` 等类名互相覆盖。
- 浏览器基线：`color-mix()`、`:has()`、CSS 自定义属性（现代 Chrome / Edge / Safari / Firefox 均支持）。

### 4.2 主题机制

对齐原型行为：

- 主题集合：`cobalt`（靛蓝，默认）、`spruce`（松间）、`iris`（鸢尾）、`graphite`（石墨）。
- 存储：`localStorage`，key `fc-theme`；可选兼容 `?theme=` 查询参数，切换后通过 `history.replaceState` 更新 URL 参数。偏好保存在当前浏览器且按源隔离：工作区主域与各项目门户子域各自独立，门户首次访问默认 `cobalt`，匿名访客也可以切换并被本地记住。
- 首屏防闪烁：在 `app/layout.tsx` 的 `<head>` 中放同步内联脚本，在绘制前读取主题并写入 `<html data-theme>`；`<html>` 增加 `suppressHydrationWarning`。当前 Caddy 无 CSP，内联脚本可用；以后若加 CSP，改用外部静态脚本或 nonce。
- 主题状态：新建客户端 `ThemeProvider` / `useTheme`（或基于 `useSyncExternalStore` 的轻量 hook），暴露 `theme` 与 `setTheme`；切换时更新 DOM 属性、localStorage、派发事件（可选）。
- `ThemeSwitch`（**已确认：包括公开门户**）：
  - 工作区顶栏（项目/版本/审计页）
  - 编辑器顶栏（紧凑图标）
  - 公开门户顶栏（紧凑图标，匿名访客可见）
  - 登录页右上角（悬浮按钮）
  - 不包含 `themes.html` 配色对比页（仅原型参考）
- 弹层定位：沿用“相对按钮绝对定位 + 视口边界夹紧”的实现，不回退到 `position: fixed`，避免 `backdrop-filter` 祖先成为包含块导致偏移。
- 多标签页同步：监听 `storage` 事件同步同一源下的主题（可选）。

**门户主色优先级：** 项目配置的 `doc.primaryColor` 优先于主题的门户默认主色。门户内联样式设置 `--portal-primary`（未配置时回退到当前主题的 `--portal-default-primary`），主题变量控制纸底、代码块、语义色等中性部分。公开门户显示切换器后，访客切换主题会改变中性色及未配置主色时的默认主色，但不会覆盖项目已配置的 `primaryColor`、Logo 与名称。

### 4.3 共享组件

把原型的 DOM 注入/原生 JS 逻辑改为 React 组件：

| 组件 | 职责 |
| --- | --- |
| `Icon` | 原型的 SVG sprite 改为内联 `<symbol>` 静态 sprite + `<use>`，不做运行时注入；不新增图标库依赖 |
| `BrandMark` | 品牌 SVG，`bm-*` 类由主题变量着色 |
| `ThemeProvider` / `useTheme` / `ThemeSwitch` | 主题读取、切换、持久化、切换器 UI |
| `Modal` | 封装原生 `<dialog>` + `showModal()` / `close()`；处理焦点返回、Esc、点击遮罩关闭；沿用居中样式与内部 `.dialog-body` 滚动 |
| `ToastProvider` / `useToast` | 替换原型的 toast 注入，统一右下角/移动端定位与 `aria-live` |
| `WorkspaceShell` | 工作区侧栏 + 顶栏 + 面包屑 + 快捷搜索入口；减少各页面重复拉取 `/api/me`、`/api/projects` 的逻辑（或由页面注入数据） |
| 基础组件 | `Button`、`Badge`、`Field`、`Tabs` 等轻量封装；类名保持与原型一致，便于直接套用 CSS |
| 搜索弹层 | 工作区快搜（⌘K）与门户搜索分别实现；支持 ↑↓、Enter、Esc 与分组展示 |

### 4.4 字体

原型通过 Google Fonts `<link>` 引入 Instrument Serif、Inter、JetBrains Mono，中文走系统回退。

**已确认：样式优先，自托管字体。**

- 把三个拉丁字体的 woff2 提交到仓库，使用 `next/font/local` 自托管，避免运行时外网请求和首屏字体闪烁。
- 字体栈、字重、字号与行高对齐原型；保留系统字体作为技术回退（`Instrument Serif` → 宋体/Georgia；`Inter` → 苹方/Noto Sans；`JetBrains Mono` → 系统等宽）。
- 不引入完整中文 Web Font（体积过大），继续依赖系统中文字体。

### 4.5 目录建议

```
apps/web/
  app/
    layout.tsx                 # 引入全局样式、主题首屏脚本
    page.tsx                   # 保持入口
    projects/...               # 路由文件不变
    v/...                      # 门户路由不变
  components/
    ui/                        # Icon、BrandMark、Button、Badge、Modal、Toast、Tabs、ThemeSwitch 等
    shell/                     # WorkspaceShell、侧栏、顶栏
    portal/                    # 门户布局、版本菜单、门户搜索
    workspace-home.tsx         # 迁移后页面组件
    project-screen.tsx
    version-screen.tsx
    page-screen.tsx
    portal-screen.tsx
    ...
  styles/
    tokens.css
    themes.css
    base.css
    layout.css
    components.css
    prose.css
```

## 5. 页面迁移方案

### 5.1 登录 / 注册 / 邀请 / 工作区首页（`WorkspaceHome`）

原型参考：`auth.html`、`index.html`。

- 保留现有逻辑：`/api/surface` 分流、`/api/me`、注册、登录、邀请链接、切换组织、退出、项目列表、成员列表、邀请成员、创建项目、转让所有权、移除成员、`HealthStatus`。
- 布局改造：
  - 未登录状态：左右分栏登录页（左侧品牌介绍，右侧表单）；注册/登录切换；密码显隐；必填校验；`HealthStatus` 放到页脚。
  - 已登录状态：`WorkspaceShell`（深色侧栏 + 顶栏 + 快捷搜索）+ 项目卡片网格 + 成员表格 + 邀请侧卡。
- 交互替换：
  - 原型中预填的演示数据移除。
  - 「新建项目」改为 `Modal` 表单，提交 `POST /api/projects` 后追加卡片（真实响应数据，不写死）。
  - 邀请成员调用 `POST /api/invitations`，生成注册链接展示；已有账号直接加入。
  - `window.confirm`（转让/移除）替换为确认弹窗。
  - 侧栏项目快捷入口：复用 `/api/projects` 数据；分组导航链接到真实路由。
- 数据缺口：项目描述、更新时间、门户在线状态在 API 中不存在，不展示或后续补字段；项目卡片保留 `displayName`、`hostLabel`、角色、`latestVersionLabel` / 未指定 latest。

### 5.2 项目设置页（`ProjectScreen`）

原型参考：`project.html`。

- 保留现有逻辑：项目详情、成员、项目搜索、创建版本、设为 latest、门户外观保存、Logo 上传、项目角色分配、移除成员。
- 布局改造：
  - 项目头部（标记、名称、主机标签复制、角色、门户入口、新建版本按钮）。
  - 标签页：版本 / 门户外观 / 成员 / 搜索（客户端状态切换，可支持 hash）。
- 交互替换：
  - 版本列表：版本行、状态徽标、latest、打开版本；「设为 latest」调用 `POST /api/projects/{id}/latest`；只有已发布版本显示可设置。
  - 门户外观：表单 + 右侧迷你门户实时预览；名称、主色输入与预设色块实时更新 `--preview-primary`；保存调用 `PUT /api/projects/{id}/portal`；Logo 上传调用 `POST /api/attachments` 并保存 `logoAttachmentId`。
  - 成员：角色下拉调用 `PUT /api/projects/{id}/members/{userId}`；移除走组织成员接口；无权限时隐藏对应控件（沿用 `canAssignProjectRoles`、`canManageMembers`）。
  - 搜索：保留真实 `/api/projects/{id}/search` 调用；原型中的即时本地过滤不迁移，改为提交/防抖请求，展示 loading、错误、空结果、截断提示；结果字段复用 `SearchPageHit` / `SearchOperationHit`。
- 数据缺口：版本发布日期由第一批 API 在 `VersionState` 增加 `publishedAt`（数据库已有该列）；页面数/分组数可在版本详情页由 `VersionPages` 数组计算，项目版本列表中的计数先省略或随第一批补聚合查询。搜索接口按关键词返回，不能像原型一样无查询时展示本地全量结果。

### 5.3 版本工作区（`VersionScreen`）

原型参考：`version.html`。

- 保留现有逻辑：版本详情、创建页面、发布版本、规格列表、规格解析预览与保存、分组可见性切换、分组下线。
- 布局改造：
  - 版本头部（标题、已发布/latest 徽标、描述、门户入口、发布按钮）。
  - 状态提示条 + 主体两栏：左侧页面列表、API 分组列表；右侧发布状态卡、OpenAPI 规格卡、导出入口。
- 交互替换：
  - 「新建页面」（**已确认**）：弹窗只填标题与 slug（正文留空），提交调用 `POST .../pages`，成功后用返回的 `nodeId` 跳转到现有编辑器路由继续写正文；服务端错误（如 slug 重复）展示在字段附近。不新增 `/pages/new` 路由。
  - 「发布这一版」：发布确认弹窗展示将要发布的变更摘要，确认后调用 `POST .../publish`，更新状态与 Toast。
  - 「导入规格」：三步弹窗（输入 → 解析预览 → 保存草稿）对接 `POST .../specs/preview` 与 `POST .../specs`；保留「替换已有规格」选择；解析失败整次拒绝的错误展示保留。
  - 分组操作：可见性切换与下线调用现有接口；无管理员权限时隐藏。
  - 导出按钮：如后端已有导出接口则接入，否则暂不显示或标记待接入。
- 数据缺口（重点）：
  - 现有 `VersionPages` / `PageItem` / `GroupItem` 只有 `published`（是否存在快照），**不能判断草稿是否领先快照**。原型的「草稿有改动 / 已同步 / N 项待发布变更」放入**第二批 API 改动**：在内容模块读取层比较草稿与快照，返回节点级 `draftChanged` 与版本级待发布摘要（无需改表结构）。
  - 在第二批字段就绪前，前端先以「已有快照 / 尚未发布」降级展示，发布确认弹窗展示通用说明；字段就绪后切换为「草稿有改动 / 已同步 / 待发布变更清单」，接口按增量字段兼容。
  - 规格保存时间由第一批 API 在 `SpecSummary` 增加 `updatedAt`（数据库 `spec.updated_at` 已有）；页面与分组总数可从 `VersionPages` 数组计算；分组操作数暂不提供；页面修改时间不引入（`node_draft` 无 `updated_at`，需要迁移，暂不做）。
  - 规格列表目前由 `SpecImportSection` 内部加载，移到右栏时需提升状态或独立拉取 `GET .../specs`。

### 5.4 页面编辑器（`PageScreen`）

原型参考：`editor.html`。

- 保留现有逻辑：读取草稿/回退已发布快照、保存草稿、附件上传并插入正文、可见性保存、下线、只读快照视图、链接目标映射 `linkTargets`、`Missing` 视图。
- 布局改造：
  - 顶栏：返回版本、面包屑、保存状态、保存草稿按钮。
  - 元信息栏：slug、可见性徽标与管理员下拉、已发布快照提示、作者。
  - 主区分栏：左编辑区（CodeMirror 6）、右实时预览（`MarkdownView`）；移动端切换「编辑 / 预览」。
  - 底部状态栏：字符数、行数、实时预览状态。
- 交互替换：
  - 保留 CodeMirror 6，通过 CSS 变量与 `EditorView.theme` / 高亮样式匹配新配色；工具栏按钮调用现有 `insertAtCursor` 插入 Markdown。
  - 附件上传沿用现有 `POST /api/attachments` 与插入逻辑；粘贴/文件选择行为保持一致。
  - 保存按钮调用现有 `PUT .../pages/{id}`；保存状态与 Toast 反馈。
  - 预览区复用 `MarkdownView`；`packages/render` 输出的是标准 Markdown（没有原型中的 callout HTML、带语言头的代码块），提示块用 `blockquote` 样式处理，代码块不依赖语言切换/复制按钮等原型假交互。
- 数据缺口：页面修改时间、自动保存状态不在 API 中，不展示或后续接入。

### 5.5 公开门户（`PortalScreen`）

原型参考：`portal.html`、`portal-api.html`。

- 保留现有逻辑：按 Host / `/api/portal` 读取已发布内容、版本切换、页面与分组渲染、链接改写（`MarkdownView`）、404 统一为「不存在」、门户搜索。
- 布局改造：
  - 顶栏：Logo/项目名、指南/API 参考切换、版本下拉、搜索按钮（⌘K）、**主题切换按钮（已确认：匿名访客也可见）**。
  - 三栏：左侧文档导航（页面与 API 分组、可折叠操作子项）、中间正文、右侧本页目录（窄屏隐藏）。
  - 指南页：衬线标题、导语、元信息、`.prose` 排版、代码块、表格、提示块、上下篇。
  - API 分组页：可折叠接口卡片，方法徽标、路径、摘要、说明、锚点定位（`operation.anchor`）。
  - 搜索：弹层 UI + 键盘导航，调用 `/api/portal/search`，展示页面与操作结果及截断提示。
- 数据缺口：
  - `PortalOperation` 只有 `method`、`path`、`operationId`、`summary`、`description`、`tags`，**没有参数表、请求/响应示例、状态码**；原型的参数表与多语言代码块是静态示例。该项作为**独立第二阶段纵切**，本轮只展示现有字段；后续需在导入端口提取结构化字段、扩展快照表并在发布时冻结复制，门户读模型不解析原文。
  - `PortalDocument.nav` 只有 `{ title, slug }`，没有分组下的操作子列表；该项放入**第二批 API 改动**（读 `operation_snapshot`）。字段就绪前侧栏操作子项只在当前分组页（`doc.group` 存在）时展开，其余页面只显示分组标题。
  - 门户搜索弹层不能本地全量过滤；空关键词的行为取决于后端，前端按查询结果展示。
  - 版本切换使用真实路由 `/v/{label}` 与 `router.push` / `Link`；按钮提交搜索时保持现有 `version` 参数。
- 门户主色与主题：`doc.primaryColor` 通过内联样式写入 `--portal-primary`，优先于当前主题的 `--portal-default-primary`；访客切换主题只改变纸底、代码块、语义色与未配置主色时的默认主色，不覆盖项目已配置的主色、Logo 与名称。匿名访客的主题选择保存在当前门户源下的 `localStorage`。

### 5.6 审计页（暂不纳入）

- 原型：`audit.html`。
- 现状：`apps/web` 无审计路由与组件；`modules/audit` 只有 `package-info.java`，事件写入与查询接口均未实现（`audit_event` 表与动作枚举已建）。
- 处理：本轮样式迁移不包含审计页；待后端补齐事件写入（同事务）与查询接口后，按同一套设计系统作为独立纵切补充路由与页面。

## 6. 原型演示交互与真实实现对照

| 原型演示 | 真实实现 |
| --- | --- |
| 主题切换器由 `prototype.js` 注入 DOM | React `ThemeProvider` + `ThemeSwitch` 组件 |
| 项目搜索本地数组即时过滤 | 调用 `/api/projects/{id}/search`（提交或防抖），展示 loading / 错误 / 截断 |
| 新建项目、新建版本、发布、导入等模拟提交 | 调用现有对应 API；成功后用响应更新状态并弹 Toast |
| 导入规格三步弹窗 | `POST .../specs/preview` → `POST .../specs` |
| 发布确认清单静态文案 | 发布调用 `POST .../publish`；清单内容受 API 数据限制（见 5.3） |
| 门户 API 参考参数表 / 示例 | 本轮不实现（无对应 API 字段），独立第二阶段纵切；本轮仅展示现有字段 |
| 门户搜索本地全量数据过滤 | 调用 `/api/portal/search?q=&version=` |
| 复制主机地址 | `navigator.clipboard` + 失败回退；Toast 反馈 |
| 外观实时预览 | React 状态驱动 `--preview-primary` 与文本；保存走现有接口 |
| `window.confirm` 确认 | 统一 `Modal` 确认弹窗 |
| 代码块语言切换 / 复制按钮（门户） | 仅当渲染输出/数据支持代码语言与内容时再做；当前 MarkdownView 为标准代码块 |

## 7. API 数据缺口与补齐计划

后端现状核对与已确认的分批处理：

| 缺口 | 后端现状 | 改动量 | 计划 |
| --- | --- | --- | --- |
| 版本 `publishedAt` | `product_version.published_at` 已存在，`Projects.versions` 查询已取出但 `VersionState` 未返回 | 低：record 加字段并透传 | **第一批同步补** |
| 规格 `updatedAt` | `spec.updated_at` 已存在，`SpecImports.list` 未查询 | 低：查询多取一列，`SpecSummary` 加字段 | **第一批同步补** |
| 项目版本列表页面/分组计数 | 无现成字段，需要按版本聚合统计 | 低到中：一条聚合查询 | 第一批可选（版本详情可从 `VersionPages` 数组计算） |
| 草稿有改动 / 已同步 / N 项待发布变更 | `PageItem/GroupItem.published` 只表示有无快照，需比较 `node_draft` 与 `node_snapshot`；无需改表 | 中：内容读取层差异语义 + 测试 | **第二批**；字段就绪前前端降级为「已有快照 / 尚未发布」 |
| 门户侧栏分组操作子列表 | `operation_snapshot` 与 `SnapshotSpecs.operations` 已具备按分组读取能力 | 中低：扩展 `PortalNavItem` 或等价读模型 | **第二批（可选）** |
| 项目描述、更新时间、门户在线状态 | `ProjectSummary` / `ProjectDetail` 无对应字段，数据库也无项目描述列 | 涉及 schema 或状态派生，不属于样式迁移必需 | 不迁移；卡片保留 `displayName`、`hostLabel`、角色、`latestVersionLabel` |
| 页面修改时间 / 自动保存状态 | `PageItem` 无时间字段；`node_draft` 表无 `updated_at` | 中：需要迁移 + 保存路径写入时间 | 暂不做；仅展示作者与发布状态 |
| API 分组操作数 | `GroupItem` 无操作数字段；`SpecSummary.operationCount` 是整份规格总数 | 低到中 | 暂不提供 |
| 门户 API 参数表、请求/响应示例、状态码 | `operation_draft` / `operation_snapshot` 只有 method、path、operationId、summary、description、tags；OpenAPI 解析只允许在 `importport` 进行，门户读模型不能解析原文 | 中高：新迁移 + 解析端口提取 + 发布冻结复制 + 已发布读取端口 + 门户读模型 + 类型与测试 | **独立第二阶段纵切**，本轮不做；本轮只展示现有字段 |
| 审计日志列表与筛选 | `audit_event` 表、动作枚举、索引已建好，但 `modules/audit` 只有 `package-info.java`，成员/发布/导入/下线都未写事件，无查询接口 | 中高：事务内写事件 + 权限查询接口 + 对象名称解析 + 前端页面 | **独立纵切后置**，本轮不做 |

说明：第一批与第二批均为向后兼容的增量 JSON 字段，同步更新 `apps/web/lib/types.ts` 与相关接口测试；不改领域边界（Web 不承担业务规则，门户只读已发布快照）。

## 8. 分阶段实施计划

### 阶段 0：确认决策

已于 2026-12-17 确认，见第 11 节；直接进入阶段 1。

### 阶段 1：基础设施（复杂度：中）

- 拆分并迁移 `tokens.css` / `themes.css` / `base.css` / `layout.css` / `components.css` / `prose.css`
- `layout.tsx` 接入全局样式、主题首屏脚本、`suppressHydrationWarning`
- 实现 `Icon`、`BrandMark`、`ThemeProvider` / `useTheme`、`ThemeSwitch`（覆盖登录页、工作区、编辑器与公开门户）
- 实现 `Modal`、`Toast`、`Tabs` 等基础组件
- 自托管三个拉丁字体 woff2（`next/font/local`），中文使用系统字体回退
- 退出标准：四套主题可切换并持久化；基础样式在任一页面验证通过；`npm run build` 通过

### 阶段 1B：第一批 API 只读字段（并行，复杂度：低）

- 后端补充 `VersionState.publishedAt`、`SpecSummary.updatedAt`；视需要补充项目版本列表的页面/分组计数聚合
- 更新 `apps/web/lib/types.ts` 与相关接口测试
- 退出标准：现有 API 测试通过，前端类型可用

### 阶段 2：登录与工作区首页（复杂度：低）

- 迁移 `WorkspaceHome`（登录/注册/邀请 + 工作区首页）
- 接入 `WorkspaceShell`（侧栏、顶栏、快搜）
- 验证：注册、登录、邀请、切换组织、创建/邀请项目、成员操作、退出/401 跳转

### 阶段 3：项目设置页（复杂度：中）

- 迁移 `ProjectScreen` 四个标签页与 `ProjectSearch`
- 门户外观实时预览、Logo 上传、版本 latest、成员角色
- 版本列表使用第一批 `publishedAt`
- 搜索改为真实接口请求
- 验证：项目参数非法提示、权限控制、外观保存后门户生效

### 阶段 4：版本工作区与编辑器（复杂度：中高）

- 迁移 `VersionScreen`、`SpecImportSection`、`PageScreen`
- 发布确认、导入规格三步弹窗、新建页面流程（弹窗填标题 + slug → `POST .../pages` → 跳转编辑器）
- CodeMirror 6 主题适配；编辑器分栏、工具栏、附件插入、预览
- 规格保存时间使用第一批 `updatedAt`；草稿差异字段未到达前使用降级文案
- 验证：发布/下线/可见性权限、导入失败回滚提示、草稿保存不影响快照、草稿与只读视图切换

### 阶段 5：公开门户（复杂度：中高）

- 迁移 `PortalScreen`：顶栏、版本菜单、主题切换器（匿名访客可见）、侧栏、目录、正文 `.prose`、API 分组卡片、门户搜索弹层
- 门户主色与主题默认值的优先级：项目 `primaryColor` / Logo / 名称优先于主题默认
- 侧栏分组操作子列表在第二批 API 就绪前只展开当前分组页
- 验证：缺失页面/未发布/内部/未知主机统一呈现「不存在」、版本切换、搜索范围、移动端导航抽屉、匿名访客主题切换与持久化

### 阶段 6：清理与回归（复杂度：低）

- 移除旧 `globals.css` 中不再使用的规则与原型专用样式
- 全页面四主题 × 桌面/平板/移动端检查
- 检查可访问性（键盘、焦点、Esc、对比度、`prefers-reduced-motion`）
- `npm run build` 与现有功能回归

### 后续纵切（不阻塞本轮）

- **第二批 API**：草稿差异标记 / 版本待发布摘要（内容读取层）；门户侧栏分组操作子列表。前端在字段就绪后补充「草稿有改动 / 已同步 / 待发布变更清单」与完整侧栏。
- **门户 API 参考详情**：导入端口提取参数/请求体/响应 → 快照表扩展 → 发布冻结复制 → 门户读模型；单独立项。
- **审计页**：后端补齐事件写入（同事务）与查询接口后实现页面。
- **页面修改时间**：如后续需要，增加 `node_draft.updated_at` 迁移与写入。

## 9. 测试与验收

- 构建：`apps/web` 执行 `npm run build`（TS strict）无错误。
- 主题：四套主题在登录页、工作区、项目、版本、编辑器、门户（指南/API，含匿名访客）即时切换；刷新保持；无首屏闪烁；切换器弹层不越界；门户项目主色优先于主题默认主色；工作区与门户各自按源持久化。
- 交互回归：
  - 401 跳转 `/`、404 统一 `Missing`
  - 权限控制与改造前一致（`canWrite`、`isAdmin`、`canManageMembers`、`canAssignProjectRoles`）
  - 所有网络请求仍在 Web 侧调用 `/api`，租户/发布/导入规则仍在 API
  - Markdown 链接改写与「（不可用）」语义不变
  - 门户对未发布/内部/其它组织/未知地址仍统一表现为不存在
- 响应式：375 / 390 / 768 / 1024 / 1440 宽度无横向溢出；弹窗、侧栏、编辑器分栏、门户三栏表现正常。
- 无障碍：表单有 label/错误提示；弹窗焦点返回；搜索弹层键盘可操作；颜色对比度满足 WCAG AA（设计令牌已按 4.5:1 校验）。
- 原型迁移后新增部分可选冒烟测试（如 Playwright）；项目当前无 UI 测试基建，不作为前置条件。

## 10. 风险与应对

| 风险 | 说明 | 应对 |
| --- | --- | --- |
| API 字段缺口 | 原型有草稿差异、计数、时间、门户操作详情等，接口没有 | 第一批同步补 `publishedAt` / `updatedAt`；第二批补草稿差异与门户导航操作子项；门户 API 详情与审计独立后置；其余按第 7 节降级或省略 |
| 门户主色与主题叠加 | 门户显示主题切换器，访客切换可能改变中性色；项目配置了主色则必须优先 | 内联 `--portal-primary` 覆盖主题默认值；四主题下验证门户对比度与品牌一致性 |
| 新旧全局样式冲突 | 旧 `globals.css` 与原型都有 `.portal`、`.prose`、`.card`、`.tabs` | 整体替换旧样式，不追加共存 |
| 主题闪烁 / 水合警告 | 主题保存在 localStorage，SSR 无法预知 | `<head>` 同步脚本 + `<html suppressHydrationWarning>` |
| DOM 注入改为 React 时的回归 | 原型大量直接操作 DOM | 用组件状态重写，不保留原型脚本 |
| CodeMirror 配色与布局 | 默认高亮样式与新主题不一致 | CSS 变量 + `EditorView.theme` / HighlightStyle 适配 |
| 字体缺失 | Google Fonts 外链不可控 | 已确认自托管三个拉丁字体 woff2；保留系统字体作为技术回退 |
| 弹窗 / 弹层定位回归 | backdrop-filter 包含块、动画溢出产生滚动条 | 沿用已修复方案：dialog 居中 + `overflow: visible`；主题弹层相对按钮定位并夹紧 |
| 缺少 UI 自动化测试 | 当前无前端测试 | 构建 + 全页面手工/脚本检查；必要时补 Playwright 冒烟 |
| 审计页缺后端 | `modules/audit` 无实现、无接口 | 本轮不纳入，作为独立纵切后置 |

## 11. 已确认决策与后续事项

### 已确认（2026-12-17）

1. **主题切换器范围与持久化**：登录页、工作区、编辑器与**公开门户**均显示切换器（匿名访客可见）；主题保存在浏览器 `localStorage`，不按账号/组织持久化；工作区与各门户子域按源各自独立，首次默认 `cobalt`；门户项目配置的 `primaryColor`、Logo、名称优先于主题默认值。
2. **API 缺口**：按第 7 节分批补齐——第一批同步补 `VersionState.publishedAt`、`SpecSummary.updatedAt`（及可选的版本列表计数聚合）；第二批补草稿差异标记/版本待发布摘要、门户侧栏操作子项；门户 API 参考参数/示例与审计页作为独立纵切后置；项目描述、页面修改时间、分组操作数等本轮不补。
3. **新建页面流程**：版本页弹窗只填标题与 slug，调用 `POST .../pages`，成功后用返回的 `nodeId` `router.push` 到现有编辑器路由写正文；不新增 `/pages/new` 路由。
4. **字体**：样式优先，自托管 Instrument Serif / Inter / JetBrains Mono 的 woff2（`next/font/local`）；中文继续系统字体回退。
5. **配色对比页**：`themes.html` 只保留在 `prototype/` 作为设计参考，不进入产品页面。
6. **审计页**：本轮迁移不包含；待后端审计写入与查询能力完成后作为独立纵切补齐。

### 后续事项（不阻塞本轮）

- **门户 API 参考详情**：需要导入端口、快照表与门户读模型联动扩展，单独立项并定义 OpenAPI 字段覆盖范围（参数、请求体、响应、示例等）。
- **审计页**：后端补齐事件写入（成员邀请/移除/角色变更/版本发布/下线/规格导入，同事务）与查询接口后，再按同一套设计系统实现页面。
- **第二批 API**：草稿差异标记与版本待发布摘要、门户侧栏分组操作子列表；前端在字段到达前使用降级展示。
- **页面修改时间**：如后续需要，增加 `node_draft.updated_at` 迁移与写入。