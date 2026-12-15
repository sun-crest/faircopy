package faircopy.content.workspace;

import java.util.UUID;

/** 版本页上的 API 分组条目。分组不进 Markdown 编辑器，只有标题、路径、可见性和发布状态。 */
public record GroupItem(
    UUID nodeId, String title, String slug, String visibility, boolean published) {}
