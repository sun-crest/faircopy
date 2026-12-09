package faircopy.content.published;

import java.util.UUID;

/** 已发布的 API 分组节点快照。可见性在 node 上，门户读取时过滤。 */
public record PublishedGroup(UUID nodeId, String title, String slug, int sort, String visibility) {}
