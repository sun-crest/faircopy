package faircopy.server;

import faircopy.identity.ActiveSession;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import faircopy.org.Accounts;
import faircopy.org.InvitationPreview;
import faircopy.org.InvitationResult;
import faircopy.org.MemberSummary;
import faircopy.org.Memberships;
import faircopy.org.OrganizationSummary;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
class MemberController {

  private final Accounts accounts;
  private final Memberships memberships;

  MemberController(Accounts accounts, Memberships memberships) {
    this.accounts = accounts;
    this.memberships = memberships;
  }

  @GetMapping("/api/organizations")
  List<OrganizationSummary> organizations(HttpServletRequest request) {
    return memberships.organizations(current(request).userId());
  }

  @PostMapping("/api/session/organization")
  AccountController.SessionView switchOrganization(
      @RequestBody SwitchRequest body, HttpServletRequest request) {
    ActiveSession current = current(request);
    if (body.organizationId() == null || body.organizationId().isBlank()) {
      throw DomainException.invalid("请选择组织");
    }
    ActiveSession next =
        memberships.switchOrganization(
            current.sessionId(), new OrgId(parse(body.organizationId())));
    return AccountController.SessionView.from(next, memberships.organizations(next.userId()));
  }

  @GetMapping("/api/members")
  List<MemberSummary> members(HttpServletRequest request) {
    ActiveSession session = current(request);
    return memberships.members(session.orgId(), session.userId());
  }

  @PostMapping("/api/invitations")
  InvitationResult invite(@RequestBody InviteRequest body, HttpServletRequest request) {
    ActiveSession session = current(request);
    return memberships.invite(session.orgId(), session.userId(), body.email());
  }

  @GetMapping("/api/invitations/{invitationId}")
  InvitationPreview invitation(@PathVariable UUID invitationId, HttpServletRequest request) {
    AccountController.requireWorkspace(request);
    return memberships.preview(invitationId);
  }

  @DeleteMapping("/api/members/{userId}")
  ResponseEntity<Void> remove(@PathVariable UUID userId, HttpServletRequest request) {
    ActiveSession session = current(request);
    memberships.remove(session.orgId(), session.userId(), new UserId(userId));
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/api/organization/owner")
  ResponseEntity<Void> transfer(@RequestBody UserRequest body, HttpServletRequest request) {
    ActiveSession session = current(request);
    memberships.transferOwnership(
        session.orgId(), session.userId(), new UserId(parse(body.userId())));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/api/projects/{projectId}/members")
  List<MemberSummary> projectMembers(@PathVariable UUID projectId, HttpServletRequest request) {
    ActiveSession session = current(request);
    return memberships.projectMembers(session.orgId(), session.userId(), projectId);
  }

  @PutMapping("/api/projects/{projectId}/members/{userId}")
  ResponseEntity<Void> assignRole(
      @PathVariable UUID projectId,
      @PathVariable UUID userId,
      @RequestBody RoleRequest body,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    memberships.assignProjectRole(
        session.orgId(), session.userId(), projectId, new UserId(userId), body.role());
    return ResponseEntity.noContent().build();
  }

  private ActiveSession current(HttpServletRequest request) {
    AccountController.requireWorkspace(request);
    return SessionCookies.read(request)
        .flatMap(accounts::session)
        .orElseThrow(DomainException::unauthorized);
  }

  private static UUID parse(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException | NullPointerException error) {
      throw DomainException.notFound();
    }
  }

  record InviteRequest(String email) {}

  record SwitchRequest(String organizationId) {}

  record UserRequest(String userId) {}

  record RoleRequest(String role) {}
}
