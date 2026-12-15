package faircopy.spec.links;

import faircopy.content.published.PublishedDocuments;
import faircopy.content.published.PublishedPage;
import faircopy.identity.OrgId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/** 门户当前版本的链接目标：只含已发布且公开的页面和公开分组下的操作。不依赖草稿查询。 */
public final class PortalLinks {

  private final DSLContext dsl;
  private final PublishedDocuments published;

  public PortalLinks(DSLContext dsl, PublishedDocuments published) {
    this.dsl = dsl;
    this.published = published;
  }

  public LinkTargets portal(OrgId orgId, UUID projectId, UUID versionId, String versionLabel) {
    Map<String, String> pages = new LinkedHashMap<>();
    for (PublishedPage page : published.list(orgId, projectId, versionId, true)) {
      pages.put(page.slug(), "/v/" + versionLabel + "/" + page.slug());
    }
    Map<String, String> operations = new LinkedHashMap<>();
    OperationTargets.snapshots(dsl, orgId, projectId, versionId, true)
        .forEach(
            (key, operation) ->
                operations.put(
                    key,
                    "/v/"
                        + versionLabel
                        + "/"
                        + operation.groupSlug()
                        + "#"
                        + OperationAnchors.of(operation.method(), operation.path())));
    return new LinkTargets(pages, operations);
  }
}
