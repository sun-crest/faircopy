package faircopy.search;

import java.util.UUID;

/** 操作命中。身份是规格 id 加 method 加 path；分组标题与 slug 用于展示和链接。 */
public record OperationHit(
    UUID specId,
    String method,
    String path,
    String operationId,
    String summary,
    UUID groupNodeId,
    String groupTitle,
    String groupSlug,
    UUID versionId,
    String versionLabel,
    String snippet,
    String source,
    String url) {}
