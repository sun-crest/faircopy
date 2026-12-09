package faircopy.portal;

import java.util.List;

/** 门户文档。选中的是页面时 page 非空，选中的是 API 分组时 group 非空。 */
public record PortalDocument(
    String displayName,
    String primaryColor,
    String version,
    List<String> versions,
    List<PortalNavItem> nav,
    PortalPage page,
    PortalGroup group) {}
