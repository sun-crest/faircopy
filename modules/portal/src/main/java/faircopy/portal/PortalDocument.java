package faircopy.portal;

import java.util.List;

public record PortalDocument(
    String displayName,
    String primaryColor,
    String version,
    List<String> versions,
    List<PortalNavItem> pages,
    PortalPage page) {}
