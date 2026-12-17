package faircopy.portal;

import faircopy.attachment.Attachments;
import faircopy.content.published.PublishedDocuments;
import faircopy.content.published.PublishedGroup;
import faircopy.content.published.PublishedPage;
import faircopy.project.PortalSite;
import faircopy.project.PortalSites;
import faircopy.project.PortalVersion;
import faircopy.search.SearchResults;
import faircopy.search.published.PublishedSearch;
import faircopy.spec.links.LinkTargets;
import faircopy.spec.links.OperationAnchors;
import faircopy.spec.links.PortalLinks;
import faircopy.spec.published.PublishedOperation;
import faircopy.spec.published.PublishedSpecs;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 门户只读已发布且公开的快照。组织来自主机解析出的项目。 */
public final class PortalReadModel {

  private final PortalSites sites;
  private final PublishedDocuments documents;
  private final PublishedSpecs specs;
  private final PublishedSearch search;
  private final PortalLinks links;

  public PortalReadModel(
      PortalSites sites,
      PublishedDocuments documents,
      PublishedSpecs specs,
      PublishedSearch search,
      PortalLinks links) {
    this.sites = sites;
    this.documents = documents;
    this.specs = specs;
    this.search = search;
    this.links = links;
  }

  public Optional<PortalDocument> open(String hostLabel, String versionLabel, String slug) {
    Optional<PortalSite> resolved = sites.resolve(hostLabel);
    if (resolved.isEmpty()) {
      return Optional.empty();
    }
    PortalSite site = resolved.get();
    Optional<PortalVersion> version = selectVersion(site, versionLabel);
    if (version.isEmpty()) {
      return Optional.empty();
    }
    UUID projectId = site.projectId();
    UUID versionId = version.get().id();
    List<PublishedPage> pages = documents.list(site.orgId(), projectId, versionId, true);
    List<PublishedGroup> groups = documents.groups(site.orgId(), projectId, versionId, true);
    List<PortalNavItem> nav = mergedNav(pages, groups);
    if (nav.isEmpty()) {
      return Optional.empty();
    }
    LinkTargets linkTargets =
        links.portal(site.orgId(), projectId, versionId, version.get().label());
    String target = (slug == null || slug.isBlank()) ? nav.getFirst().slug() : slug;
    PublishedPage selectedPage = selectPage(pages, target);
    if (selectedPage != null) {
      return Optional.of(
          new PortalDocument(
              site.displayName(),
              site.primaryColor(),
              logoUrl(site),
              version.get().label(),
              versionLabels(site),
              nav,
              linkTargets,
              new PortalPage(selectedPage.title(), selectedPage.slug(), selectedPage.body()),
              null));
    }
    PublishedGroup selectedGroup = selectGroup(groups, target);
    if (selectedGroup == null) {
      return Optional.empty();
    }
    return Optional.of(
        new PortalDocument(
            site.displayName(),
            site.primaryColor(),
            logoUrl(site),
            version.get().label(),
            versionLabels(site),
            nav,
            linkTargets,
            null,
            new PortalGroup(
                selectedGroup.title(),
                selectedGroup.slug(),
                specs
                    .operations(site.orgId(), projectId, versionId, selectedGroup.nodeId())
                    .stream()
                    .map(PortalReadModel::operation)
                    .toList())));
  }

  /** 门户搜索沿用打开页面的版本规则：显式版本必须是已发布版本，否则用 latest。 没有任何已发布且公开内容时整体不存在，和门户其他读路径一样。 */
  public Optional<PortalSearch> search(String hostLabel, String versionLabel, String query) {
    Optional<PortalSite> resolved = sites.resolve(hostLabel);
    if (resolved.isEmpty()) {
      return Optional.empty();
    }
    PortalSite site = resolved.get();
    Optional<PortalVersion> version = selectVersion(site, versionLabel);
    if (version.isEmpty()) {
      return Optional.empty();
    }
    UUID projectId = site.projectId();
    UUID versionId = version.get().id();
    if (!documents.hasPublicContent(site.orgId(), projectId, versionId)) {
      return Optional.empty();
    }
    SearchResults results =
        search.search(site.orgId(), projectId, versionId, version.get().label(), query);
    return Optional.of(new PortalSearch(version.get().label(), results));
  }

  private static PortalOperation operation(PublishedOperation operation) {
    return new PortalOperation(
        operation.method(),
        operation.path(),
        operation.operationId(),
        operation.summary(),
        operation.description(),
        operation.tags(),
        OperationAnchors.of(operation.method(), operation.path()),
        operation.details().parameters(),
        operation.details().requestBody(),
        operation.details().responses());
  }

  private static String logoUrl(PortalSite site) {
    return site.logoAttachmentId() == null
        ? null
        : Attachments.canonicalUrl(site.logoAttachmentId());
  }

  private static List<PortalNavItem> mergedNav(
      List<PublishedPage> pages, List<PublishedGroup> groups) {
    List<NavEntry> entries = new ArrayList<>();
    for (PublishedPage page : pages) {
      entries.add(new NavEntry(page.title(), page.slug(), page.sort()));
    }
    for (PublishedGroup group : groups) {
      entries.add(new NavEntry(group.title(), group.slug(), group.sort()));
    }
    entries.sort(Comparator.comparingInt(NavEntry::sort).thenComparing(NavEntry::slug));
    return entries.stream().map(entry -> new PortalNavItem(entry.title(), entry.slug())).toList();
  }

  private static PublishedPage selectPage(List<PublishedPage> pages, String slug) {
    for (PublishedPage page : pages) {
      if (page.slug().equals(slug)) {
        return page;
      }
    }
    return null;
  }

  private static PublishedGroup selectGroup(List<PublishedGroup> groups, String slug) {
    for (PublishedGroup group : groups) {
      if (group.slug().equals(slug)) {
        return group;
      }
    }
    return null;
  }

  private List<String> versionLabels(PortalSite site) {
    return sites.publishedVersions(site.orgId(), site.projectId()).stream()
        .map(PortalVersion::label)
        .toList();
  }

  private Optional<PortalVersion> selectVersion(PortalSite site, String versionLabel) {
    if (versionLabel == null || versionLabel.isBlank()) {
      if (site.latestVersionId() == null || site.latestVersionLabel() == null) {
        return Optional.empty();
      }
      return Optional.of(new PortalVersion(site.latestVersionId(), site.latestVersionLabel()));
    }
    return sites.publishedByLabel(site.orgId(), site.projectId(), versionLabel);
  }

  private record NavEntry(String title, String slug, int sort) {}
}
