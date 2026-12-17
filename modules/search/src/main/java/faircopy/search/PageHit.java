package faircopy.search;

import java.util.UUID;

/** 页面命中。source 为 draft 或 published，url 由领域查询按工作区或门户生成。 */
public record PageHit(
    UUID nodeId,
    String title,
    String slug,
    UUID versionId,
    String versionLabel,
    String snippet,
    String source,
    String url) {}
