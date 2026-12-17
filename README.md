# Faircopy

Faircopy 是一个面向团队的多租户 API 文档平台：用 Markdown 编写指南，用 OpenAPI 3 描述 API，在同一个版本树里编辑，整版发布后通过项目子域名的公开门户展示。

核心模型是 **草稿与已发布快照分离**：编辑、附件上传与规格导入只写草稿；只有整版发布才把该版本全部草稿冻结为已发布快照。公开门户只呈现已发布且公开的内容，未发布、内部、其它组织或未知地址对外统一表现为不存在。

## 功能概览

- **组织与成员**：注册即创建组织；支持多组织切换、邀请成员（已有账号直接加入，否则生成注册链接）、转让所有权、移除成员；组织角色与项目角色分离。
- **项目与版本**：一个组织多个项目，项目拥有独立主机标签与公开门户；版本相互隔离；`latest` 由项目管理员手动指定，新版本发布不会自动切换。
- **内容编辑**：Markdown 页面编辑器（CodeMirror 6）与实时预览；草稿保存、预览、可见性（内部 / 公开）、节点级下线；编辑器内上传并插入图片或附件。
- **OpenAPI 导入**：粘贴或上传 OpenAPI 3 JSON / YAML，先解析预览再保存草稿；支持替换已有规格；解析失败整次拒绝，成功导入不影响已发布副本。
- **公开门户**：`{project}.平台域名` 按版本展示指南与 API 分组；版本切换、门户搜索、匿名可用的四套配色切换、可选择项目主色与 Logo。
- **搜索**：工作区搜索限当前项目（编辑者可见草稿，内部读者不可见）；门户搜索限当前项目、当前已发布版本中已发布且公开的正文与 API 操作。
- **隔离与权限**：每条租户查询带组织标识；组织成员、项目管理员、编辑者、内部读者与外部读者的能力边界由 Java 领域模块统一执行。
- **界面**：工作区、编辑器与门户采用同一套设计令牌与四套配色（靛蓝 / 松间 / 鸢尾 / 石墨），自托管拉丁字体，支持响应式与键盘操作。

## 技术栈

| 层 | 选型 |
| --- | --- |
| Web | TypeScript、Next.js 16（App Router）、React 19、CodeMirror 6 |
| 正文渲染 | `packages/render`：remark / rehype，编辑预览与公开门户共用 |
| API / Worker | Java 25、Spring Boot 4、Spring MVC、jOOQ、Flyway、db-scheduler |
| 数据库 | PostgreSQL 17 / 18（Compose 使用 18），唯一业务真源 |
| 附件 | S3 兼容对象存储（本地 Compose 使用 MinIO），桶不公开 |
| 反向代理 | Caddy 2：同源转发 `/api` 到 API，其余转发到 Web |
| 部署 | Docker Compose（api、worker、web、postgres、minio、proxy） |
| 样式 | 全局 CSS 变量 + 语义类名 + React 组件，无 Tailwind / UI 框架 |

## 架构

前后端分离的模块化单体，一个仓库、两种语言、三个进程：

```mermaid
flowchart TB
  browser[浏览器]
  proxy[反向代理]
  web[Web Next.js 只渲染]
  api[API Java 租户与事务]
  worker[Worker 同一套 Java 模块]
  db[(PostgreSQL)]
  obj[对象存储]
  browser --> proxy
  proxy --> web
  proxy -->|"同源 /api JSON"| api
  api --> db
  api --> obj
  worker --> db
```

- **Web** 只渲染 Markdown、收集输入并调用同源 `/api`，不承载业务规则。
- **API** 是浏览器访问的唯一 HTTP 入口，负责 Host 解析、会话、租户条件、事务与 Flyway 迁移。
- **Worker** 与 API 共用同一个 JAR，直接调用领域模块，不启动 Web 服务器，也不执行迁移；当前消费邀请邮件任务（通过可替换的 `InvitationMailer`，本地实现记录日志）。
- 领域规则位于 `modules/` 下的 Java 模块，门户读模型不依赖草稿查询，规格解析端口是 Jackson 2 / swagger-parser 的唯一落点。

更完整的范围、技术决策与表结构见 [文档](#文档)。

## 快速开始

### 使用 Docker Compose（推荐）

前置条件：已安装 Docker 与 Docker Compose。

```bash
docker compose up -d --build
```

首次构建需要下载 Gradle / npm 依赖，并启动 PostgreSQL、MinIO、API、Worker、Web 与 Caddy。等待 `api` 健康后：

- 工作区：<http://localhost:8088>
- 公开门户：`http://<项目主机标签>.localhost:8088`

首次使用建议按以下路径体验：

1. 打开工作区，注册账号并创建组织。
2. 新建项目，填写项目名称与主机标签（例如 `docs`）。
3. 进入项目，新建版本，再新建页面或导入 OpenAPI 规格。
4. 新节点默认可见性为「内部」；由项目管理员在编辑器中把页面改为「公开」，或在版本页把 API 分组改为「公开」。
5. 在版本页点击「发布这一版」，随后在项目设置里把该版本「设为 latest」。
6. 打开 `http://docs.localhost:8088` 查看公开门户。

说明：

- 现代浏览器通常会把 `*.localhost` 解析到 `127.0.0.1`；若无法访问，请在系统 hosts 中把 `<主机标签>.localhost` 指向 `127.0.0.1`（Compose 通过 `FAIRCOPY_PARENT_DOMAIN=localhost` 与 `FAIRCOPY_PLATFORM_HOST=localhost` 配置）。
- 查看容器状态：`docker compose ps`；重启服务：`docker compose restart`；修改代码后重建：`docker compose up -d --build api worker web`。
- 仅停止服务可保留本地数据：`docker compose stop`。当前 `compose.yaml` 未声明持久卷，执行 `docker compose down` 会删除 Postgres / MinIO 容器及其中的数据。

### 本地开发

不使用 Compose 时需要自行提供 PostgreSQL、S3 兼容对象存储与反向代理。推荐流程仍是上面的 Compose；在后端或前端本地调试时：

```bash
# Java 构建与检查（需要 Java 25，Gradle 由 wrapper 提供；集成测试使用 Testcontainers）
./gradlew check
./gradlew :apps:server:bootJar

# 生成 JAR 后，按「配置项」设置环境变量并分别启动 API 与 Worker
FAIRCOPY_PROCESS=api java -jar apps/server/build/libs/faircopy.jar
FAIRCOPY_PROCESS=worker java -jar apps/server/build/libs/faircopy.jar

# Web 构建与启动（Node 22+，Compose 使用 Node 24）
cd apps/web
npm ci
npm run build
npm start

# Markdown 渲染测试
cd packages/render
npm test
```

本地裸跑时，浏览器仍需通过同一个源访问页面与 `/api`：可参考 `deploy/Caddyfile`，把 `/api/*` 转发到 API（默认 `127.0.0.1:8080`），其余转发到 Next.js（默认 `3000`）。

## 配置项

后端通过环境变量配置（`.yaml` 中给出默认值的除外）：

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `FAIRCOPY_PROCESS` | `api` | 进程角色：`api` 或 `worker` |
| `FAIRCOPY_DB_URL` | 必填 | JDBC 连接串，例如 `jdbc:postgresql://postgres:5432/faircopy` |
| `FAIRCOPY_DB_USER` | 必填 | 数据库用户 |
| `FAIRCOPY_DB_PASSWORD` | 必填 | 数据库密码 |
| `FAIRCOPY_S3_ENDPOINT` | 空 | S3 / MinIO 端点；为空时附件存储不可用 |
| `FAIRCOPY_S3_BUCKET` | `faircopy` | 附件桶 |
| `FAIRCOPY_S3_ACCESS_KEY` | 空 | 对象存储访问密钥 |
| `FAIRCOPY_S3_SECRET_KEY` | 空 | 对象存储密钥 |
| `FAIRCOPY_PLATFORM_HOST` | 空 | 工作区主机名（本地为 `localhost`） |
| `FAIRCOPY_PARENT_DOMAIN` | 空 | 门户项目子域名的父域名（本地为 `localhost`）；Web 也用它生成门户入口 |
| `FAIRCOPY_SESSION_SECURE` | `true` | 会话 Cookie 是否仅限 HTTPS；本地 HTTP 需设为 `false` |
| `FAIRCOPY_SESSION_TTL_DAYS` | `14` | 会话有效天数 |
| `FAIRCOPY_ATTACHMENT_MAX_BYTES` | `10485760` | 单个附件大小上限 |
| `FAIRCOPY_ATTACHMENT_MAX_REQUEST_BYTES` | `11534336` | 附件请求体大小上限 |

`compose.yaml` 中的数据库、MinIO 凭据与 `FAIRCOPY_SESSION_SECURE=false` 仅用于本地演示，部署到公网前必须替换并配置正确的域名、HTTPS 与通配证书。

## 测试与检查

| 命令 | 覆盖内容 |
| --- | --- |
| `./gradlew check` | Java 单元与集成测试（含 Testcontainers PostgreSQL）、模块依赖方向、源码边界与 Spotless 格式检查 |
| `cd packages/render && npm test` | Markdown 渲染与链接改写测试 |
| `cd apps/web && npm run build` | Web 生产构建与 TypeScript strict 检查 |

当前仓库暂无前端单元测试或端到端测试基建。

## 目录结构

```text
.
├── apps/
│   ├── server/              Spring Boot HTTP 适配、API / Worker 入口与集成测试
│   └── web/                 Next.js 工作区、编辑器、公开门户与全局样式
├── modules/                 Java 领域模块
│   ├── identity/            邮箱密码、会话
│   ├── org/                 组织、成员、邀请、所有权
│   ├── project/             项目、版本、latest、门户配置
│   ├── content/             节点、草稿、已发布快照、发布与下线
│   ├── spec/                OpenAPI 导入、规格与链接解析
│   ├── search/              工作区与门户搜索
│   ├── attachment/          附件授权与对象存储
│   ├── portal/              门户只读模型
│   ├── audit/               审计模块占位（表结构已建，事件写入与查询待补齐）
│   └── operator/            运营方模块（占位）
├── packages/
│   └── render/              共享 Markdown 渲染包（remark / rehype）
├── docs/                    范围冻结、技术栈 ADR、架构与前端迁移方案
├── prototype/               静态高保真原型与四套配色设计参考
├── deploy/                  api / web Dockerfile 与 Caddyfile
├── compose.yaml             本地完整栈编排
└── LICENSE
```

## 文档

| 文档 | 内容 |
| --- | --- |
| [docs/mvp-scope.md](docs/mvp-scope.md) | 第一期范围冻结、角色、发布语义与验收标准 |
| [docs/adr-001-stack.md](docs/adr-001-stack.md) | 技术栈与进程边界决策 |
| [docs/architecture.md](docs/architecture.md) | 模块依赖、内容模型、表结构与事务边界 |
| [docs/frontend-style-migration.md](docs/frontend-style-migration.md) | 原型到 Next.js 的样式迁移方案与已确认决策 |
| [prototype/README.md](prototype/README.md) | 静态原型页面地图与配色方案说明 |

## 当前边界

原型中的部分界面尚未有对应后端能力，当前实现按以下边界降级或留空：

- 门户 API 参考目前展示方法、路径、摘要与操作说明，不包含参数表、请求 / 响应示例与状态码。
- 版本页与发布确认暂不提供逐项草稿差异与待发布变更摘要；门户侧栏操作子项仅在当前分组页展开。
- 导出功能（Markdown / OpenAPI）待后端接口接入，版本页导出卡片显示「待接入」。
- 审计页、运营方后台、页面修改时间尚未实现；`prototype/` 中的 `audit.html`、`portal-api.html` 参数表与代码示例仅作设计参考。
- 搜索过滤规则均在 API 完成；Web 不在浏览器侧做本地全量过滤。

## 开源协议

本项目以 [MIT License](LICENSE) 开源。

第三方资源说明：

- 自托管的 Instrument Serif、Inter、JetBrains Mono 字体遵循 SIL Open Font License 1.1。
- 其余依赖（Spring Boot、Next.js、React、CodeMirror、remark / rehype 等）分别遵循各自的开源许可证。