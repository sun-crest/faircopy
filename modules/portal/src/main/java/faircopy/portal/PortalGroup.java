package faircopy.portal;

import faircopy.spec.published.PublishedOperation;
import java.util.List;

/** 门户上选中的 API 分组：标题与它下面已发布且公开的操作。 */
public record PortalGroup(String title, String slug, List<PublishedOperation> operations) {}
