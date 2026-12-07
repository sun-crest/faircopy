package faircopy.content.published;

import java.util.UUID;

public record PublishedPage(
    UUID nodeId,
    String title,
    String slug,
    String body,
    int sort,
    String visibility,
    String authorName) {}
