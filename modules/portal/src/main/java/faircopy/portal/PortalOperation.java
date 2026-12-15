package faircopy.portal;

import java.util.List;

/** 门户分组里的公开操作。anchor 由服务端生成，分组页用它作为滚动锚点。 */
public record PortalOperation(
    String method,
    String path,
    String operationId,
    String summary,
    String description,
    List<String> tags,
    String anchor) {}
