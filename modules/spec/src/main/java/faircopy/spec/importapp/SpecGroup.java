package faircopy.spec.importapp;

import java.util.UUID;

/** 草稿树里的一个 API 分组节点。tag 为空串表示未分组，整份规格一组时为 null。 */
public record SpecGroup(UUID nodeId, String tag, String title, String slug) {}
