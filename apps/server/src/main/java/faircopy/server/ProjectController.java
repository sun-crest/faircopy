package faircopy.server;

import static faircopy.server.AccountController.requireWorkspace;

import faircopy.content.draft.DraftDocuments;
import faircopy.content.draft.DraftPage;
import faircopy.content.publishing.Publishing;
import faircopy.content.workspace.PageItem;
import faircopy.content.workspace.VersionPages;
import faircopy.content.workspace.WorkspaceReading;
import faircopy.identity.ActiveSession;
import faircopy.identity.DomainException;
import faircopy.org.Accounts;
import faircopy.project.PortalSettings;
import faircopy.project.ProjectDetail;
import faircopy.project.ProjectSummary;
import faircopy.project.Projects;
import faircopy.project.VersionState;
import faircopy.spec.links.LinkTargets;
import faircopy.spec.links.WorkspaceLinks;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
class ProjectController {

  private final Accounts accounts;
  private final Projects projects;
  private final DraftDocuments drafts;
  private final Publishing publishing;
  private final WorkspaceReading reading;
  private final PortalSettings portalSettings;
  private final WorkspaceLinks links;

  ProjectController(
      Accounts accounts,
      Projects projects,
      DraftDocuments drafts,
      Publishing publishing,
      WorkspaceReading reading,
      PortalSettings portalSettings,
      WorkspaceLinks links) {
    this.accounts = accounts;
    this.projects = projects;
    this.drafts = drafts;
    this.publishing = publishing;
    this.reading = reading;
    this.portalSettings = portalSettings;
    this.links = links;
  }

  @GetMapping("/api/projects")
  List<ProjectSummary> list(HttpServletRequest request) {
    ActiveSession session = current(request);
    return projects.list(session.orgId(), session.userId());
  }

  @PostMapping("/api/projects")
  ProjectSummary create(@RequestBody CreateProject body, HttpServletRequest request) {
    ActiveSession session = current(request);
    return projects.create(session.orgId(), session.userId(), body.name(), body.hostLabel());
  }

  @GetMapping("/api/projects/{projectId}")
  ProjectDetail get(@PathVariable UUID projectId, HttpServletRequest request) {
    ActiveSession session = current(request);
    return projects.get(session.orgId(), session.userId(), projectId);
  }

  @PostMapping("/api/projects/{projectId}/versions")
  VersionState addVersion(
      @PathVariable UUID projectId, @RequestBody CreateVersion body, HttpServletRequest request) {
    ActiveSession session = current(request);
    return projects.addVersion(session.orgId(), session.userId(), projectId, body.label());
  }

  @PostMapping("/api/projects/{projectId}/latest")
  ResponseEntity<Void> latest(
      @PathVariable UUID projectId, @RequestBody LatestRequest body, HttpServletRequest request) {
    ActiveSession session = current(request);
    projects.setLatest(session.orgId(), session.userId(), projectId, id(body.versionId()));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/api/projects/{projectId}/versions/{versionId}")
  VersionPages version(
      @PathVariable UUID projectId, @PathVariable UUID versionId, HttpServletRequest request) {
    ActiveSession session = current(request);
    return reading.openVersion(session.orgId(), session.userId(), projectId, versionId);
  }

  @PostMapping("/api/projects/{projectId}/versions/{versionId}/pages")
  DraftPage createPage(
      @PathVariable UUID projectId,
      @PathVariable UUID versionId,
      @RequestBody PageRequest body,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    return drafts.create(
        session.orgId(),
        session.userId(),
        projectId,
        versionId,
        body.title(),
        body.slug(),
        body.body());
  }

  @PutMapping("/api/projects/{projectId}/versions/{versionId}/pages/{nodeId}")
  DraftPage updatePage(
      @PathVariable UUID projectId,
      @PathVariable UUID versionId,
      @PathVariable UUID nodeId,
      @RequestBody PageRequest body,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    return drafts.update(
        session.orgId(),
        session.userId(),
        projectId,
        versionId,
        nodeId,
        body.title(),
        body.slug(),
        body.body());
  }

  @GetMapping("/api/projects/{projectId}/versions/{versionId}/pages/{nodeId}")
  DraftPage preview(
      @PathVariable UUID projectId,
      @PathVariable UUID versionId,
      @PathVariable UUID nodeId,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    return reading.openDraft(session.orgId(), session.userId(), projectId, versionId, nodeId);
  }

  @GetMapping("/api/projects/{projectId}/versions/{versionId}/published/{nodeId}")
  PageItem publishedPage(
      @PathVariable UUID projectId,
      @PathVariable UUID versionId,
      @PathVariable UUID nodeId,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    return reading
        .openPublished(session.orgId(), session.userId(), projectId, versionId, nodeId)
        .orElseThrow(DomainException::notFound);
  }

  @PutMapping("/api/projects/{projectId}/portal")
  PortalSettings.PortalConfig portal(
      @PathVariable UUID projectId, @RequestBody PortalRequest body, HttpServletRequest request) {
    ActiveSession session = current(request);
    return portalSettings.update(
        session.orgId(),
        session.userId(),
        projectId,
        body.displayName(),
        optionalId(body.logoAttachmentId()),
        body.primaryColor());
  }

  @GetMapping("/api/projects/{projectId}/versions/{versionId}/link-targets")
  LinkTargets linkTargets(
      @PathVariable UUID projectId, @PathVariable UUID versionId, HttpServletRequest request) {
    ActiveSession session = current(request);
    return links.workspace(session.orgId(), session.userId(), projectId, versionId);
  }

  @PutMapping("/api/projects/{projectId}/nav-policy")
  ResponseEntity<Void> navPolicy(
      @PathVariable UUID projectId,
      @RequestBody NavPolicyRequest body,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    projects.updateNavPolicy(session.orgId(), session.userId(), projectId, body.policy());
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/api/projects/{projectId}/versions/{versionId}/pages/{nodeId}/visibility")
  ResponseEntity<Void> visibility(
      @PathVariable UUID projectId,
      @PathVariable UUID versionId,
      @PathVariable UUID nodeId,
      @RequestBody VisibilityRequest body,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    publishing.visibility(
        session.orgId(), session.userId(), projectId, versionId, nodeId, body.visibility());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/api/projects/{projectId}/versions/{versionId}/publish")
  ResponseEntity<Void> publish(
      @PathVariable UUID projectId, @PathVariable UUID versionId, HttpServletRequest request) {
    ActiveSession session = current(request);
    publishing.publish(session.orgId(), session.userId(), projectId, versionId);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/api/projects/{projectId}/versions/{versionId}/pages/{nodeId}/unpublish")
  ResponseEntity<Void> unpublish(
      @PathVariable UUID projectId,
      @PathVariable UUID versionId,
      @PathVariable UUID nodeId,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    publishing.unpublish(session.orgId(), session.userId(), projectId, versionId, nodeId);
    return ResponseEntity.noContent().build();
  }

  private ActiveSession current(HttpServletRequest request) {
    requireWorkspace(request);
    return SessionCookies.read(request)
        .flatMap(accounts::session)
        .orElseThrow(DomainException::unauthorized);
  }

  private static UUID id(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException | NullPointerException error) {
      throw DomainException.notFound();
    }
  }

  private static UUID optionalId(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException error) {
      throw DomainException.invalid("Logo 必须属于同一组织");
    }
  }

  record CreateProject(String name, String hostLabel) {}

  record CreateVersion(String label) {}

  record LatestRequest(String versionId) {}

  record NavPolicyRequest(String policy) {}

  record PortalRequest(String displayName, String logoAttachmentId, String primaryColor) {}

  record PageRequest(String title, String slug, String body) {}

  record VisibilityRequest(String visibility) {}
}
