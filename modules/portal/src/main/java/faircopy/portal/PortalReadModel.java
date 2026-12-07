package faircopy.portal;

import faircopy.content.published.PublishedDocuments;
import faircopy.search.published.PublishedSearch;
import faircopy.spec.published.PublishedSpecs;

/** 门户读模型只接已发布端口。 */
public record PortalReadModel(
    PublishedDocuments documents, PublishedSpecs specs, PublishedSearch search) {}
