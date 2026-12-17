package faircopy.server;

import static faircopy.server.AccountController.requireWorkspace;

import faircopy.identity.ActiveSession;
import faircopy.identity.DomainException;
import faircopy.org.Accounts;
import faircopy.portal.PortalReadModel;
import faircopy.portal.PortalSearch;
import faircopy.search.SearchResults;
import faircopy.search.draft.DraftSearch;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 搜索只是读路径：工作区限当前项目，门户按主机解析组织与版本。过滤全部在领域查询里完成。 */
@RestController
@Profile("api")
class SearchController {

  private final Accounts accounts;
  private final DraftSearch draftSearch;
  private final PortalReadModel portal;

  SearchController(Accounts accounts, DraftSearch draftSearch, PortalReadModel portal) {
    this.accounts = accounts;
    this.draftSearch = draftSearch;
    this.portal = portal;
  }

  @GetMapping("/api/projects/{projectId}/search")
  SearchResults workspace(
      @PathVariable UUID projectId,
      @RequestParam(required = false) String q,
      HttpServletRequest request) {
    requireWorkspace(request);
    ActiveSession session =
        SessionCookies.read(request)
            .flatMap(accounts::session)
            .orElseThrow(DomainException::unauthorized);
    return draftSearch.search(session.orgId(), session.userId(), projectId, q);
  }

  @GetMapping("/api/portal/search")
  PortalSearch portal(
      HttpServletRequest request,
      @RequestParam(required = false) String version,
      @RequestParam(required = false) String q) {
    return portal
        .search(PortalController.label(request), version, q)
        .orElseThrow(DomainException::notFound);
  }
}
