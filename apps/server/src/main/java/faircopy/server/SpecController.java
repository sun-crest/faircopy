package faircopy.server;

import static faircopy.server.AccountController.requireWorkspace;

import faircopy.identity.ActiveSession;
import faircopy.identity.DomainException;
import faircopy.org.Accounts;
import faircopy.spec.importapp.ImportedSpec;
import faircopy.spec.importapp.SpecImports;
import faircopy.spec.importapp.SpecSummary;
import faircopy.spec.importport.ParsedSpec;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** OpenAPI 导入。预览只解析不写库，保存走领域事务，失败整份回滚。 */
@RestController
@Profile("api")
class SpecController {

  private final Accounts accounts;
  private final SpecImports imports;

  SpecController(Accounts accounts, SpecImports imports) {
    this.accounts = accounts;
    this.imports = imports;
  }

  @PostMapping("/api/projects/{projectId}/versions/{versionId}/specs/preview")
  ParsedSpec preview(
      @PathVariable UUID projectId,
      @PathVariable UUID versionId,
      @RequestBody SpecImportRequest body,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    return imports.preview(
        session.orgId(), session.userId(), projectId, versionId, body.document());
  }

  @PostMapping("/api/projects/{projectId}/versions/{versionId}/specs")
  ImportedSpec importDocument(
      @PathVariable UUID projectId,
      @PathVariable UUID versionId,
      @RequestBody SpecImportRequest body,
      HttpServletRequest request) {
    ActiveSession session = current(request);
    return imports.importDocument(
        session.orgId(),
        session.userId(),
        projectId,
        versionId,
        body.document(),
        idOrNull(body.specId()));
  }

  @GetMapping("/api/projects/{projectId}/versions/{versionId}/specs")
  List<SpecSummary> list(
      @PathVariable UUID projectId, @PathVariable UUID versionId, HttpServletRequest request) {
    ActiveSession session = current(request);
    return imports.list(session.orgId(), session.userId(), projectId, versionId);
  }

  private ActiveSession current(HttpServletRequest request) {
    requireWorkspace(request);
    return SessionCookies.read(request)
        .flatMap(accounts::session)
        .orElseThrow(DomainException::unauthorized);
  }

  private static UUID idOrNull(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException error) {
      throw DomainException.notFound();
    }
  }

  record SpecImportRequest(String document, String specId) {}
}
