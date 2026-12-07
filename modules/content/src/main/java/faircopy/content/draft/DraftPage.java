package faircopy.content.draft;

import java.util.UUID;

public record DraftPage(
    UUID nodeId,
    String title,
    String slug,
    String body,
    int sort,
    String visibility,
    boolean published,
    String authorName) {}
