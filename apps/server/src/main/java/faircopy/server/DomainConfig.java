package faircopy.server;

import faircopy.content.draft.DraftDocuments;
import faircopy.content.draft.PageDrafts;
import faircopy.content.published.PublishedAttachments;
import faircopy.content.published.PublishedDocuments;
import faircopy.content.published.SnapshotAttachments;
import faircopy.content.published.SnapshotDocuments;
import faircopy.content.publishing.Publishing;
import faircopy.content.workspace.WorkspaceReading;
import faircopy.identity.IdentityProvider;
import faircopy.identity.PasswordHasher;
import faircopy.identity.PasswordIdentity;
import faircopy.identity.Sessions;
import faircopy.identity.Users;
import faircopy.org.Accounts;
import faircopy.org.Memberships;
import faircopy.portal.PortalReadModel;
import faircopy.project.PortalSettings;
import faircopy.project.PortalSiteLookup;
import faircopy.project.PortalSites;
import faircopy.project.ProjectAccess;
import faircopy.project.Projects;
import faircopy.search.draft.DraftSearch;
import faircopy.search.draft.DraftSearchQuery;
import faircopy.search.published.PublishedSearch;
import faircopy.search.published.PublishedSearchQuery;
import faircopy.spec.importapp.SpecImports;
import faircopy.spec.links.PortalLinks;
import faircopy.spec.links.WorkspaceLinks;
import faircopy.spec.published.PublishedSpecs;
import faircopy.spec.published.SnapshotSpecs;
import org.jooq.DSLContext;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("api")
@EnableConfigurationProperties(FaircopyProperties.class)
class DomainConfig {

  @Bean
  PasswordHasher passwordHasher() {
    return new BcryptPasswordHasher();
  }

  @Bean
  Users users(DSLContext dsl, PasswordHasher hasher) {
    return new Users(dsl, hasher);
  }

  @Bean
  Sessions sessions(DSLContext dsl) {
    return new Sessions(dsl);
  }

  @Bean
  IdentityProvider identityProvider(Users users) {
    return new PasswordIdentity(users);
  }

  @Bean
  Accounts accounts(DSLContext dsl, Users users, Sessions sessions, IdentityProvider identities) {
    return new Accounts(dsl, users, sessions, identities);
  }

  @Bean
  Memberships memberships(DSLContext dsl, Users users, Sessions sessions) {
    return new Memberships(dsl, users, sessions);
  }

  @Bean
  ProjectAccess projectAccess(DSLContext dsl) {
    return new ProjectAccess(dsl);
  }

  @Bean
  Projects projects(DSLContext dsl, ProjectAccess access) {
    return new Projects(dsl, access);
  }

  @Bean
  PortalSites portalSites(DSLContext dsl) {
    return new PortalSiteLookup(dsl);
  }

  @Bean
  PortalSettings portalSettings(DSLContext dsl, ProjectAccess access) {
    return new PortalSettings(dsl, access);
  }

  @Bean
  DraftDocuments draftDocuments(DSLContext dsl, ProjectAccess access, Projects projects) {
    return new PageDrafts(dsl, access, projects);
  }

  @Bean
  PublishedDocuments publishedDocuments(DSLContext dsl) {
    return new SnapshotDocuments(dsl);
  }

  @Bean
  PublishedAttachments publishedAttachments(DSLContext dsl) {
    return new SnapshotAttachments(dsl);
  }

  @Bean
  Publishing publishing(DSLContext dsl, ProjectAccess access, Projects projects) {
    return new Publishing(dsl, access, projects);
  }

  @Bean
  WorkspaceReading workspaceReading(
      ProjectAccess access,
      Projects projects,
      DraftDocuments drafts,
      PublishedDocuments published) {
    return new WorkspaceReading(access, projects, drafts, published);
  }

  @Bean
  PublishedSpecs publishedSpecs(DSLContext dsl) {
    return new SnapshotSpecs(dsl);
  }

  @Bean
  SpecImports specImports(DSLContext dsl, ProjectAccess access, Projects projects) {
    return new SpecImports(dsl, access, projects);
  }

  @Bean
  DraftSearch draftSearch(DSLContext dsl, ProjectAccess access) {
    return new DraftSearchQuery(dsl, access);
  }

  @Bean
  PublishedSearch publishedSearch(DSLContext dsl) {
    return new PublishedSearchQuery(dsl);
  }

  @Bean
  PortalLinks portalLinks(DSLContext dsl, PublishedDocuments published) {
    return new PortalLinks(dsl, published);
  }

  @Bean
  WorkspaceLinks workspaceLinks(
      DSLContext dsl,
      ProjectAccess access,
      Projects projects,
      DraftDocuments drafts,
      PublishedDocuments published) {
    return new WorkspaceLinks(dsl, access, projects, drafts, published);
  }

  @Bean
  PortalReadModel portalReadModel(
      PortalSites sites,
      PublishedDocuments documents,
      PublishedSpecs specs,
      PublishedSearch search,
      PortalLinks links) {
    return new PortalReadModel(sites, documents, specs, search, links);
  }
}
