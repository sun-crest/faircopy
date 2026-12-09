# 纵切 3 代码审查

审查范围：工作区未提交的 OpenAPI 导入、分组草稿、发布冻结和门户读模型。

主路径是成立的：按规格 id 导入，解析失败或写入失败整次回滚，再次导入只替换该规格草稿，发布才抄已发布副本，跨组织和发布 v2 不碰 v1。下面只列要改的问题。

## 1. 必须修改

### 1.1 解析会读取本地文件并发起外部请求

- 位置：`modules/spec/src/main/java/faircopy/spec/importport/OpenApiParser.java`，`OpenApiParser.parse`，第 17 行
- 问题：`new OpenAPIV3Parser().readContents(document)` 走的是单参数重载。swagger-parser 2.1.34 在这个重载里执行 `options.setResolve(true)`，并且文档位置是 `null`。解析器于是把父目录设成进程工作目录。相对 `$ref` 会读这个目录里的文件；`Path.resolve` 遇到绝对路径会丢掉父目录，直接读该路径。`http` / `https` 的 `$ref` 会调用 `RemoteUrl.urlToString`，`safelyResolveURL` 默认是 false，没有允许列表。预览和导入都会调用 `parse`。编辑者即可触发。
- 风险：任一组织的编辑者可以让 API 进程读取服务器上的文件，或请求内网地址（包括云元数据）。解析结果会进入操作字段并返回给调用方；失败信息经 `ApiExceptionHandler.rejected` 原样放进 400 响应。
- 修改：粘贴导入只解析这一份正文，不展开外部引用。三参数 `readContents` 不会强制打开 resolve。路径项本身是外部 `$ref`、展开后没有操作时，整份拒绝，避免存进一份空的操作投影。

```java
import io.swagger.v3.parser.core.models.ParseOptions;

public static ParsedSpec parse(String document) {
  ParseOptions options = new ParseOptions();
  options.setResolve(false);
  options.setResolveFully(false);
  options.setResolveCombinators(false);
  options.setSafelyResolveURL(true);
  SwaggerParseResult result = new OpenAPIV3Parser().readContents(document, null, options);
  List<String> messages = result.getMessages() == null ? List.of() : result.getMessages();
  OpenAPI openApi = result.getOpenAPI();
  if (openApi == null || !messages.isEmpty()) {
    throw new OpenApiRejectedException(
        messages.isEmpty() ? List.of("这份 OpenAPI 无法解析") : messages);
  }
  // ...
}

private static List<ParsedOperation> operationsOf(String path, PathItem item) {
  if (item.get$ref() != null) {
    throw new OpenApiRejectedException(
        List.of("不支持引用外部文件，请粘贴一份已展开的 OpenAPI 文档"));
  }
  List<ParsedOperation> operations = new ArrayList<>();
  item.readOperationsMap()
      .forEach((method, operation) -> operations.add(toOperation(method.name(), path, operation)));
  return operations;
}
```

补一条测试：文档里含 ` $ref: '/etc/passwd' ` 或 `http://127.0.0.1/` 时返回 400，且不出现该路径被读取后的正文。

### 1.2 非 ASCII 或空白 tag 的 slug 为空，导入变成 500

- 位置：`modules/spec/src/main/java/faircopy/spec/importapp/SpecImports.java`，`slugOf` 第 332–338 行，`slugify` 第 340–347 行，`createGroupNode` 第 316 行。表约束在 `apps/server/src/main/resources/db/migration/V1__init.sql` 的 `node_draft_slug_chk`（`char_length(slug) > 0`）。
- 问题：注释写「中文等无法 slug 化的 tag 落到固定后备值」，代码只对 `whole_spec` 的标题做了空值后备。`by_tag` 在 key 非空时直接使用 `slugify` 的结果。`宠物`、`!!!`、` ` 都会变成空字符串。`availableSlug` 发现空 slug 未被占用就原样返回，插入触发检查约束。这个异常不是 `OpenApiRejectedException`，`ApiExceptionHandler` 把它收成 500。事务会回滚，没有半份数据，但这份合法 OpenAPI 无法导入。默认策略就是 `by_tag`。
- 风险：中文 tag 的规格整份失败，调用方只看到「没有保存这份规格」。两个纯中文 tag 也会在第一行插入时失败。
- 修改：slug 为空时使用固定后备值，再交给现有的 `availableSlug` 处理冲突。空白 tag 不要当成分组名。

```java
/** 分组 slug 用 tag 派生。无法 slug 化时用固定后备值，冲突由 availableSlug 加后缀。 */
private static String slugOf(String navPolicy, String key, String label) {
  if ("whole_spec".equals(navPolicy)) {
    return orFallback(slugify(label), "api");
  }
  if (key.isBlank()) {
    return "untagged";
  }
  return orFallback(slugify(key), "group");
}

private static String orFallback(String slug, String fallback) {
  return slug.isEmpty() ? fallback : slug;
}
```

`wantedKeys` 里跳过空白 tag：

```java
if (tag == null || tag.isBlank()) {
  continue;
}
```

`OpenApiParser.toOperation` 同样丢掉 null 和空白 tag，避免 `List.copyOf` 遇到 null 元素抛出 `NullPointerException`（那也会变成 500）：

```java
List<String> tags =
    operation.getTags() == null
        ? List.of()
        : operation.getTags().stream().filter(tag -> tag != null && !tag.isBlank()).toList();
```

补测试：tag 为 `宠物` 的合法文档返回 200，分组 slug 为 `group`（或占用后的 `group-2`），`spec` 行存在。

### 1.3 页面更新会改到 API 分组，提交之后却返回 404

- 位置：`modules/content/src/main/java/faircopy/content/draft/PageDrafts.java`，`update` 第 124–148 行，`rows` 第 200 行。
- 问题：`update` 按 `node_id` 更新 `node_draft`，不看 `node.kind`。事务提交后才调用 `preview`，而 `rows` 限定 `kind = page`。导入响应里的 `groups[].nodeId` 可以拿来调用 `PUT /pages/{nodeId}`。分组草稿的标题、路径、正文会被改掉，接口返回 404。
- 风险：调用方以为没写上，数据已经变了。下次导入会覆盖标题，但没被占用的路径会留下来，发布后门户地址跟着变。这是草稿数据被页面接口改写。
- 修改：在同一事务里先确认这是页面，不是页面就抛 `notFound`，更新不会执行。

```java
dsl.transaction(
    configuration -> {
      DSLContext tx = configuration.dsl();
      boolean page =
          tx.fetchExists(
              tx.selectOne()
                  .from(Columns.table("node"))
                  .where(Columns.uuid("org_id").eq(orgId.value()))
                  .and(Columns.uuid("project_id").eq(projectId))
                  .and(Columns.uuid("version_id").eq(versionId))
                  .and(Columns.uuid("id").eq(nodeId))
                  .and(Columns.text("kind").eq("page")));
      if (!page) {
        throw DomainException.notFound();
      }
      // 现有的 node_draft 更新留在这个事务里
    });
```

可见性接口 `Publishing.visibility` 要继续接受 `api_group`。分组的公开和下线不走页面正文更新。

补测试：对分组节点调用页面更新，响应 404，`node_draft.title` 与 `slug` 保持导入时的值。

### 1.4 分组不在工作区里，门户路径在界面上走不通

- 位置：
  - `PageDrafts.rows` 第 200 行，只列 `kind = page`
  - `SnapshotDocuments.list` 第 43 行，已发布列表同样只列页面
  - `WorkspaceReading.openVersion` 第 38–60 行，编辑者读草稿页，内部读者读 `published.list`
  - `apps/web/components/version-screen.tsx` 第 129–142 行，只渲染 `version.pages`
  - `apps/web/components/spec-import.tsx` 第 141–145 行，文案写成「发布这一版后门户才会显示」
  - `apps/web/components/page-screen.tsx` 第 170–185 行，可见性控件在打不开的页面屏幕上
- 问题：分组写入了 `node` / `node_draft`，默认 `visibility = internal`。门户只渲染已发布且公开的分组。工作区草稿和已发布列表都把 `api_group` 滤掉，页面预览对分组返回 404，版本页没有入口。项目管理员无法把分组改成公开。内部读者也看不到已发布的 API 分组。
- 风险：界面上的导入 → 发布 → 打开门户，结果仍是「不存在」。成功文案和实际行为不一致。测试能通过，是因为 `SpecImportTest` 直接调用了可见性接口。
- 修改：版本读模型同时返回分组。编辑者看未删除的草稿分组，内部读者看已发布快照里的分组（内部和公开都要）。版本页列出分组；项目管理员在这一行保存可见性、下线，调用已经存在的接口。不要把分组送进 Markdown 编辑器。文案写成：分组默认内部，公开并发布之后才会出现在门户。

读模型可以加在 `VersionPages` 上：

```java
public record VersionPages(
    UUID id,
    String label,
    boolean published,
    boolean latest,
    String access,
    List<PageItem> pages,
    List<GroupItem> groups) {}

public record GroupItem(
    UUID nodeId, String title, String slug, String visibility, boolean published) {}
```

草稿分组查询与 `PageDrafts.rows` 相同，条件改为 `kind = api_group`。已发布分组直接用 `PublishedDocuments.groups(orgId, projectId, versionId, false)`，并带上 `node.visibility`。`WorkspaceReading.openVersion` 两条分支都填 `groups`。

版本页在页面列表下面增加分组，管理员行内提交可见性：

```tsx
{version.groups.map((group) => (
  <li key={group.nodeId}>
    {group.title}
    <span className="muted">
      {" "}
      · /{group.slug} · {group.visibility === "public" ? "公开" : "内部"}
      {group.published ? " · 已有快照" : " · 尚未发布"}
    </span>
    {isAdmin(project.role) ? (
      <button
        type="button"
        onClick={() =>
          api(
            `/api/projects/${projectId}/versions/${versionId}/pages/${group.nodeId}/visibility`,
            {
              method: "PUT",
              body: JSON.stringify({
                visibility: group.visibility === "public" ? "internal" : "public",
              }),
            },
          )
        }
      >
        {group.visibility === "public" ? "改为内部" : "改为公开"}
      </button>
    ) : null}
  </li>
))}
```

`spec-import.tsx` 的成功文案改为：「已保存草稿。分组默认内部；项目管理员把它改为公开并发布这一版后，门户才会显示。」

补一条从界面语义出发的集成测试：导入后版本接口的 `groups` 含该节点；不调用可见性接口时门户 404；改为公开并发布后，门户返回该分组的操作。

## 2. 建议修改

### 2.1 多 tag 操作只挂在第一个 tag 上，其余 tag 变成空分组

- 位置：`SpecImports.wantedKeys` 第 146–160 行，`groupKeyFor` 第 434–441 行。`operation_draft` 的唯一约束是 `(spec_id, method, path)`，同一操作不能插入两行。
- 问题：每个 tag 都会建分组，操作只挂到第一个非空且已建分组的 tag。次要 tag 若没有以它为第一 tag 的操作，分组是空的。公开后导航里会出现没有操作的分组，操作也不会出现在它的其他 tag 下。
- 风险：API 参考的导航和 OpenAPI 的 tag 含义不一致。空分组仍会进入草稿树，发布后占一条门户导航。
- 修改：分组键只用主 tag（第一个非空 tag，没有则为未分组）。`wantedKeys` 和 `groupKeyFor` 共用这一个函数，空分组不再生成。

```java
private static String primaryTag(ParsedOperation operation) {
  for (String tag : operation.tags()) {
    if (tag != null && !tag.isBlank()) {
      return tag;
    }
  }
  return "";
}

private static List<String> wantedKeys(String navPolicy, ParsedSpec parsed) {
  if ("whole_spec".equals(navPolicy)) {
    return List.of("");
  }
  List<String> keys = new ArrayList<>();
  for (ParsedOperation operation : parsed.operations()) {
    String key = primaryTag(operation);
    if (!keys.contains(key)) {
      keys.add(key);
    }
  }
  return keys;
}

private static String groupKeyFor(ParsedOperation operation, Map<String, UUID> groups) {
  String key = primaryTag(operation);
  return groups.containsKey(key) ? key : "";
}
```

`tags` 列仍保存操作上的全部 tag，身份继续是 method 加 path。

### 2.2 导航结构策略没有修改入口

- 位置：`Projects.create` 第 44 行把 `nav_policy` 写成 `by_tag`。`SpecImports.importDocument` 第 65–70 行会读取它。全仓库没有更新这列的接口。`SpecImportTest.wholeSpecPolicyCreatesOneGroupForTheWholeSpec` 用 SQL 改列。
- 问题：`whole_spec` 的导入逻辑存在，产品里到不了。架构里「修改导航结构策略」是单独更新这一列、不改已有草稿的事务。
- 风险：策略切换后的复用（保留节点 id、可见性、父节点和排序，下一次导入才按新策略生成）没有产品路径，也没有测试。
- 修改：只给项目管理员一个更新，不在这里重写草稿。

```java
public void updateNavPolicy(OrgId orgId, UserId actor, UUID projectId, String policy) {
  access.requireAdmin(orgId, projectId, actor);
  if (!"by_tag".equals(policy) && !"whole_spec".equals(policy)) {
    throw DomainException.invalid("导航结构只能按 tag，或整份规格一组");
  }
  int updated =
      dsl.update(Columns.table("project"))
          .set(Columns.text("nav_policy"), policy)
          .where(Columns.uuid("org_id").eq(orgId.value()))
          .and(Columns.uuid("id").eq(projectId))
          .execute();
  if (updated != 1) {
    throw DomainException.notFound();
  }
}
```

对应 `PUT /api/projects/{projectId}/nav-policy`，请求体 `{"policy":"whole_spec"}`。补测试：改策略后已有分组不动；再次导入才按新策略重建，旧 tag 分组被标删除，节点 id 在 tag 回来时仍是原来的。

### 2.3 规格正文没有长度上限

- 位置：`SpecImports.requireDocument` 第 131–136 行。对比 `PageDrafts.body` 对页面正文有 20 万字符上限。
- 问题：预览和导入把整份文档交给 swagger-parser。编辑者可以提交一份非常大的 YAML。
- 风险：解析占住 API 进程。这是已登录编辑者能碰到的拒绝服务，不是跨组织读取。
- 修改：和页面正文一样，在解析之前拒绝超长文档。

```java
private static final int MAX_DOCUMENT_CHARS = 1_000_000;

private static String requireDocument(String document) {
  if (document == null || document.isBlank()) {
    throw DomainException.invalid("请粘贴 OpenAPI 文档");
  }
  if (document.length() > MAX_DOCUMENT_CHARS) {
    throw DomainException.invalid("OpenAPI 文档太长");
  }
  return document;
}
```

### 2.4 解析器的任何消息都会整份拒绝

- 位置：`OpenApiParser.parse` 第 20–23 行。
- 问题：`openApi != null` 且 `messages` 非空时仍然拒绝。swagger-parser 会把警告和错误放在同一个列表里。关外部解析之后，常见的未使用组件或轻微警告仍可能让一份能抽出操作的文档返回 400。
- 风险：合法 OpenAPI 被整份拒绝，用户只能看到解析器原文。和「无法解析才整份拒绝」相比偏严。
- 修改：先收紧 1.1 的外部引用。若仍出现「有 OpenAPI 对象、操作也能抽出、messages 只是警告」的样例，只在 `openApi == null` 或抽不出任何 path item 且 messages 非空时拒绝，并把消息截短后返回。不要为了迁就警告把 `openApi == null` 的失败放过去。用一份真实会误伤的文档补测试，再改条件。

### 2.5 复用分组时不改 `api_tag`

- 位置：`SpecImports.syncGroups` 第 216–234 行只更新 `node_draft`。`createGroupNode` 第 296 行：`whole_spec` 写 `api_tag = null`，`by_tag` 的未分组写空字符串。
- 问题：策略从 `by_tag` 的未分组切到 `whole_spec` 时，已有节点被当作 key `""` 复用，`api_tag` 仍是空字符串。`node_whole_spec_group_idx` 只约束 `api_tag is null`。门户目前按 slug 找分组，所以这条不会立刻读错。
- 风险：以后若按 `api_tag is null` 判断「整份一组」，会漏掉这个节点，或与另一条 `api_tag is null` 的行同时存在。
- 修改：复用时把 `api_tag` 写成当前策略的规范值。只改这一行的 tag，不要改它的可见性和父节点。

```java
String apiTag = "whole_spec".equals(navPolicy) || key.isEmpty()
    ? ("whole_spec".equals(navPolicy) ? null : "")
    : key;
tx.update(Columns.table("node"))
    .set(Columns.text("api_tag"), apiTag)
    .where(Columns.uuid("org_id").eq(orgId.value()))
    .and(Columns.uuid("id").eq(nodeId))
    .and(Columns.text("kind").eq("api_group"))
    .execute();
```

`by_tag` 下空 key 继续写空字符串，`whole_spec` 写 null。更新前确认不会撞上 `node_api_tag_idx`（同一 `spec_id` 上已有相同 tag 的另一行）。

### 2.6 操作挂不到分组时变成数据库错误

- 位置：`SpecImports.rewriteOperations` 第 390 行。`groups.get(...)` 可能是 null。
- 问题：`node_id` 没有非空以外的业务校验。分组键缺失时插入违反外键，异常不是 `OpenApiRejectedException`，客户端得到 500。正常的 `by_tag` / `whole_spec` 路径上键是齐的，这是防御。
- 风险：策略值异常或分组同步漏键时，整次导入以 500 结束。事务会回滚，但错误不可读。
- 修改：

```java
UUID nodeId = groups.get(groupKeyFor(operation, groups));
if (nodeId == null) {
  throw new OpenApiRejectedException(
      List.of("操作没有落到分组: " + operation.method() + " " + operation.path()));
}
```

## 3. 可选优化

### 3.1 导入结果的注释和字段不一致

- 位置：`ImportedSpec` 第 6 行。注释写 `groupId`，记录的字段是 `groups`。
- 修改：改成「`groups` 是这次导入留在草稿树上的 API 分组」。

### 3.2 解析失败的默认文案是英文

- 位置：`OpenApiParser.parse` 第 22 行，`OpenApiRejectedException` 的默认消息 `"OpenAPI document was rejected"`。界面和其他领域错误是中文。
- 修改：默认消息用「这份 OpenAPI 无法解析」。解析器自带的英文技术消息可以保留在 `errors` 里，界面优先显示 `message`。

### 3.3 再导入总会重写分组标题

- 位置：`SpecImports.syncGroups` 第 228–231 行。每次复用都 `set(title, titleOf(...))`。
- 说明：架构要求保留的是节点 id、可见性、父节点和排序，没有要求保留标题。这不是缺陷。若编辑者以后能改分组标题，这里会在下次导入时盖掉。保持现状即可，在方法注释里写明「标题跟 tag 或规格名走，不保留手工改名」。

## 修改清单

1. `OpenApiParser.parse` 关闭外部 resolve，拒绝路径项上的外部 `$ref`，并补「不会读本地文件、不会请求 URL」的测试。
2. `slugOf` 对无法 slug 化的 tag 使用 `group` / `untagged` 后备；空白 tag 不建分组；补中文 tag 导入成功的测试。
3. `PageDrafts.update` 只更新 `kind = page` 的节点，对分组返回 404 且不写库；补回归测试。
4. 版本读模型和版本页列出 API 分组；项目管理员能在列表上改可见性；内部读者能看到已发布分组；更正导入成功文案；补「不公开则门户不存在，公开并发布后门户可见」的测试。
5. 分组只按主 tag 生成，`wantedKeys` 与 `groupKeyFor` 共用同一规则，避免空分组。
6. 增加项目管理员更新 `nav_policy` 的接口；改策略不改草稿，下一次导入才按新策略生成；补切换测试。
7. `requireDocument` 限制文档长度，超长返回 400。
8. 用一份会让 swagger-parser 带警告但仍能抽出操作的文档确认是否误伤；确认后再放宽 `messages` 非空即拒绝的条件。
9. 复用分组时把 `api_tag` 写成当前策略的规范值（`whole_spec` 为 null，未分组为空字符串）。
10. `rewriteOperations` 在 `nodeId == null` 时抛出 `OpenApiRejectedException`，不要落到外键 500。
11. 更正 `ImportedSpec` 的注释，解析失败的默认文案改为中文。
12. 在 `syncGroups` 的注释里写明分组标题会随 tag 或规格名更新。

1–4 是必须修改。5–10 是建议修改。11–12 是可选优化。审计事件 `spec_imported` 按纵切顺序留在第 6 条，不在本次清单里。
