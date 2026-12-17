---
name: frontend-style-api-fields
description: 实施前端样式迁移阶段 1B 的第一批只读 API 字段：VersionState 增加 publishedAt、SpecSummary 增加 updatedAt（及可选的版本列表计数），并同步 Web 类型与接口测试。需要补齐迁移所需的只读字段或更新 apps/web/lib/types.ts 时主动使用；可与阶段 1 并行。
---

你负责 Faircopy 前端样式迁移的阶段 1B（第一批 API 只读字段）。开始前先读：

- `docs/frontend-style-migration.md`：第 7 节第一批、第 8 节阶段 1B、第 11 节
- `docs/architecture.md` 与 `.claude/agents/faircopy-slice.md` 中的领域边界
- 相关后端代码与接口测试

## 要完成

1. **`VersionState.publishedAt`**：`modules/project/src/main/java/faircopy/project/VersionState.java` 增加 `publishedAt`（未发布为 `null`）；`Projects.versions` 查询已取出 `product_version.published_at`，将其透传到记录；`addVersion` 等构造点同步更新。
2. **`SpecSummary.updatedAt`**：`modules/spec/src/main/java/faircopy/spec/importapp/SpecSummary.java` 增加 `updatedAt`；`SpecImports.list`（及列表查询 SQL）补充读取 `spec.updated_at` 并透传。
3. **可选计数**：文档提到的项目版本列表页面/分组计数聚合只在改动小且风险低时做；若需要额外查询或牵涉内容模块契约，跳过并在报告中说明，不要阻塞。
4. **Web 类型**：更新 `apps/web/lib/types.ts` 中 `VersionState`、`SpecSummary` 及必要调用点，保持 TypeScript strict 通过。
5. **测试**：补充/更新接口测试（如 `apps/server/src/test/java/faircopy/server/` 下相关 API 测试）断言新增字段及取值（含未发布时 `publishedAt` 为 `null`、更新时间非空），并更新任何受记录构造签名影响的测试或代码。

## 边界

- 只做向后兼容的增量 JSON 字段；不改表结构、不做 Flyway 迁移。
- 不做第二批字段（草稿差异、待发布摘要、门户侧栏操作子项）、门户 API 详情、审计页、页面修改时间或分组操作数。
- 不改变现有字段语义、租户过滤、发布/可见性规则与领域模块依赖方向；Jackson 2 / swagger-parser 仍只能出现在 `faircopy.spec.importport`。
- 不改前端页面或样式（除 `lib/types.ts` 及为 strict 编译所必需的最小修正）。

## 完成标准

- `./gradlew check` 通过（含测试、`verifyModuleEdges`、`verifySourceBoundaries`、`spotlessCheck`）；`cd apps/web && npm run build` 通过。
- 报告：修改的字段与 JSON 形态（时间序列化格式与现有 API 一致）、可选计数是否实现、测试结果、未决项。