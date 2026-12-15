package faircopy.content.workspace;

import java.util.List;
import java.util.UUID;

public record VersionPages(
    UUID id,
    String label,
    boolean published,
    boolean latest,
    String access,
    List<PageItem> pages,
    List<GroupItem> groups) {}
