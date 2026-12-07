package faircopy.portal;

import faircopy.content.published.PublishedDocuments;
import faircopy.content.published.PublishedPage;
import faircopy.project.PortalSite;
import faircopy.project.PortalSites;
import faircopy.project.PortalVersion;
import faircopy.search.published.PublishedSearch;
import faircopy.spec.published.PublishedSpecs;
import java.util.List;
import java.util.Optional;

/** 门户只读已发布且公开的快照。组织来自主机解析出的项目。 */
public final class PortalReadModel {

  private final PortalSites sites;
  private final PublishedDocuments documents;
  private final PublishedSpecs specs;
  private final PublishedSearch search;

  public PortalReadModel(
      PortalSites sites,
      PublishedDocuments documents,
      PublishedSpecs specs,
      PublishedSearch search) {
    this.sites = sites;
    this.documents = documents;
    this.specs = specs;
    this.search = search;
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
    List<PublishedPage> pages =
        documents.list(site.orgId(), site.projectId(), version.get().id(), true);
    if (pages.isEmpty()) {
      return Optional.empty();
    }
    PublishedPage selected = selectPage(pages, slug);
    if (selected == null) {
      return Optional.empty();
    }
    List<String> labels =
        sites.publishedVersions(site.orgId(), site.projectId()).stream()
            .map(PortalVersion::label)
            .toList();
    return Optional.of(
        new PortalDocument(
            site.displayName(),
            site.primaryColor(),
            version.get().label(),
            labels,
            pages.stream().map(page -> new PortalNavItem(page.title(), page.slug())).toList(),
            new PortalPage(selected.title(), selected.slug(), selected.body())));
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

  private static PublishedPage selectPage(List<PublishedPage> pages, String slug) {
    if (slug == null || slug.isBlank()) {
      return pages.get(0);
    }
    for (PublishedPage page : pages) {
      if (page.slug().equals(slug)) {
        return page;
      }
    }
    return null;
  }
}
