# Faircopy 前端原型

一版可点击的静态原型，覆盖 Faircopy 第一期的工作区与公开门户主要界面。
没有构建步骤，直接用浏览器打开 `prototype/themes.html` 先选一套配色方案，再进入完整原型；也可以直接打开 `prototype/index.html`（也可以用任意静态服务器，例如 `python3 -m http.server -d prototype 8080`）。

> 所有数据均为示例，交互只在本页内存中模拟，不请求真实 API。

## 页面地图

| 文件 | 场景 | 主要看什么 |
| --- | --- | --- |
| `themes.html` | 配色方案选择 | 四套色彩方向并排对比，一键在完整原型中预览（当前默认：靛蓝 Cobalt） |
| `auth.html` | 注册 / 登录 | 左侧品牌编辑感排版，右侧表单；可切换注册与登录、显示密码 |
| `index.html` | 工作区首页 | 项目卡片、成员管理、邀请成员、新建项目对话框、⌘K 快搜 |
| `project.html` | 项目设置 | 版本列表与设为 latest、门户外观实时预览、项目成员角色、项目内搜索（可筛选） |
| `version.html` | 版本工作区 | 页面与 API 分组、草稿待发布状态、发布确认流程、OpenAPI 导入三步流程、导出入口 |
| `editor.html` | 页面草稿编辑器 | Markdown 编辑 + 实时预览、行号、工具栏插入、附件、可见性、保存草稿反馈 |
| `portal.html` | 公开门户 · 指南 | 版本切换、左侧文档导航、⌘K 搜索弹层、带语言切换的代码块、提示块、表格、上下篇 |
| `portal-api.html` | 公开门户 · API 参考 | 可展开的接口卡片、参数表、请求 / 响应示例、分组导航与目录 |
| `audit.html` | 审计日志 | 按动作筛选的审计记录 |

## 配色方案

版式、字体与组件结构保持不变，只切换色彩令牌。四套方案都在 `themes.html` 中并排展示；**每个原型页面右上角都有一个「配色」按钮**，点击即可在四套主题之间即时切换，选择会自动记忆并跟随页面跳转（`localStorage` + `?theme=cobalt|spruce|iris|graphite`）。

| 方案 | 气质 | 纸底 / 侧栏 / 主色 | 门户主色 |
| --- | --- | --- | --- |
| 靛蓝 Cobalt | 冷调科技，最接近成熟开发者工具 | `#f2f5fa` / `#0d1a32` / `#2350de` | `#1f4fd8` |
| 松间 Spruce | 雾绿纸面 + 森林绿 + 暖金点缀，编辑感 | `#f0f4ee` / `#0e211a` / `#1c6b4f` | `#1c6b4f` |
| 鸢尾 Iris | 云白紫调 + 紫罗兰，现代有设计感 | `#f4f2f9` / `#151026` / `#5b3fd1` | `#5638c9` |
| 石墨 Graphite | 中性灰白 + 纯黑 + 青柠点睛，极简锋利 | `#f3f4f4` / `#111111` / `#18181b` | `#18181b` |

设计细节：

- 工作区、公开门户、编辑器、代码块、侧栏、品牌标志、头像与状态色都从同一组语义令牌取值，换主题时整套页面一起变化。
- 公开门户主色按主题给出默认值，同时仍支持按项目在「门户外观」里单独配置。
- 所有文本与语义色组合均按 WCAG AA（≥ 4.5:1）校验过对比度。
- 标题用衬线（Instrument Serif / 宋体），界面与正文用无衬线（Inter / 苹方），代码与 Slugs 用等宽（JetBrains Mono）；中英文都准备了回退字体，离线时依然可用。
- 状态区分不依赖颜色单独表达：草稿琥珀、已发布绿、公开蓝（地球图标）、内部灰（锁图标），API 方法有固定色标与文字。

## 交互演示清单

- 配色切换：任意页面右上角的配色按钮可即时切换四套主题；配色页并排对比四套方向，点击预览会在新标签页以对应主题打开完整原型。
- 登录页：切换注册 / 登录、显示密码、表单必填校验，提交进入工作区。
- 工作区：⌘K / 顶栏搜索框打开快搜；新建项目会追加项目卡片；邀请成员会生成注册链接。
- 项目页：四个标签页；门户外观改名称 / 主色会实时更新右侧门户预览；项目内搜索支持关键词与类型筛选；`设为 latest` 会切换标记。
- 版本页：发布确认后更新发布状态与同步标记；导入规格走完「输入 → 预览 → 保存草稿」三步；分组可见性可切换。
- 编辑器：修改 Markdown 实时渲染预览、更新行号与字数；工具栏可插入格式与附件；保存后状态变为「草稿已保存」。
- 门户：版本下拉、左侧分组折叠、代码块语言切换与复制、⌘K 搜索（↑↓ 选择、回车打开）、接口卡片展开、URL hash 直达接口。

## 文件

```
prototype/
  assets/styles.css     基础设计令牌与全部组件样式
  assets/themes.css     四套配色方案的颜色令牌覆盖
  assets/theme.js       主题加载：?theme= 优先，其次 localStorage，默认 cobalt
  assets/prototype.js   图标雪碧图、标签页、对话框、门户搜索、代码块等共享交互
  *.html                各页面（自然链接互相可跳转）
```

## 与现有实现的对应

| 原型 | 现有前端 |
| --- | --- |
| `index.html` | `apps/web/components/workspace-home.tsx` |
| `project.html` | `apps/web/components/project-screen.tsx`、`project-search.tsx` |
| `version.html` | `apps/web/components/version-screen.tsx`、`spec-import.tsx` |
| `editor.html` | `apps/web/components/page-screen.tsx`、`markdown-editor.tsx`、`markdown-view.tsx` |
| `portal.html` / `portal-api.html` | `apps/web/components/portal-screen.tsx` |

若这版方向确认，下一步可以按设计令牌接入现有 Next.js 组件，或先用 Tailwind/shadcn 建立共享 UI 组件层。