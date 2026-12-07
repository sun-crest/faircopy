package faircopy.server;

import faircopy.identity.ActiveSession;
import faircopy.identity.DomainException;
import faircopy.org.Accounts;
import faircopy.org.Memberships;
import faircopy.org.OrganizationSummary;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
class AccountController {

  private final Accounts accounts;
  private final Memberships memberships;
  private final FaircopyProperties properties;

  AccountController(Accounts accounts, Memberships memberships, FaircopyProperties properties) {
    this.accounts = accounts;
    this.memberships = memberships;
    this.properties = properties;
  }

  @PostMapping("/api/register")
  SessionView register(
      @RequestBody RegisterRequest body, HttpServletRequest request, HttpServletResponse response) {
    requireWorkspace(request);
    ActiveSession session =
        body.invitationId() == null || body.invitationId().isBlank()
            ? accounts.register(
                body.email(), body.password(), body.displayName(), body.organizationName(), ttl())
            : memberships.acceptInvitation(
                invitationId(body.invitationId()), body.password(), body.displayName(), ttl());
    writeSession(response, session);
    return view(session);
  }

  @PostMapping("/api/login")
  SessionView login(
      @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
    requireWorkspace(request);
    ActiveSession session = accounts.login(body.email(), body.password(), ttl());
    writeSession(response, session);
    return view(session);
  }

  @PostMapping("/api/logout")
  ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
    requireWorkspace(request);
    SessionCookies.read(request).ifPresent(accounts::logout);
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        SessionCookies.clear(properties.getSession().isSecure()).toString());
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/api/me")
  SessionView me(HttpServletRequest request) {
    requireWorkspace(request);
    return view(requireSession(request));
  }

  @GetMapping("/api/surface")
  Map<String, String> surface(HttpServletRequest request) {
    if (HostFilter.WORKSPACE.equals(request.getAttribute(HostFilter.SURFACE))) {
      return Map.of("surface", "workspace");
    }
    return Map.of("surface", "portal");
  }

  private ActiveSession requireSession(HttpServletRequest request) {
    return SessionCookies.read(request)
        .flatMap(accounts::session)
        .orElseThrow(DomainException::unauthorized);
  }

  SessionView view(ActiveSession session) {
    return SessionView.from(session, memberships.organizations(session.userId()));
  }

  private void writeSession(HttpServletResponse response, ActiveSession session) {
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        SessionCookies.create(session.sessionId(), properties.getSession().isSecure(), ttl())
            .toString());
  }

  private Duration ttl() {
    return Duration.ofDays(properties.getSession().getTtlDays());
  }

  static void requireWorkspace(HttpServletRequest request) {
    if (!HostFilter.WORKSPACE.equals(request.getAttribute(HostFilter.SURFACE))) {
      throw DomainException.notFound();
    }
  }

  private static UUID invitationId(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException | NullPointerException error) {
      throw DomainException.notFound();
    }
  }

  record RegisterRequest(
      String email,
      String password,
      String displayName,
      String organizationName,
      String invitationId) {}

  record LoginRequest(String email, String password) {}

  record SessionView(
      String email,
      String displayName,
      String organizationId,
      String organizationName,
      String orgRole,
      List<OrganizationView> organizations) {
    static SessionView from(ActiveSession session, List<OrganizationSummary> organizations) {
      return new SessionView(
          session.email(),
          session.displayName(),
          session.orgId().value().toString(),
          session.organizationName(),
          session.orgRole(),
          organizations.stream().map(OrganizationView::from).toList());
    }
  }

  record OrganizationView(String id, String name, String role) {
    static OrganizationView from(OrganizationSummary organization) {
      return new OrganizationView(
          organization.id().toString(), organization.name(), organization.role());
    }
  }
}
