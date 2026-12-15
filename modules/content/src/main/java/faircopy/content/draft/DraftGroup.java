package faircopy.content.draft;

import java.util.UUID;

/** 草稿树里的 API 分组节点。published 表示这一版已有该分组的已发布快照。 */
public record DraftGroup(
    UUID nodeId, String title, String slug, String visibility, boolean published) {}
