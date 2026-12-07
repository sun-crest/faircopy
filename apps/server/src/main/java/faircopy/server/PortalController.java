package faircopy.server;

import faircopy.identity.DomainException;
import faircopy.portal.PortalDocument;
import faircopy.portal.PortalReadModel;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
class PortalController {

  private final PortalReadModel portal;

  PortalController(PortalReadModel portal) {
    this.portal = portal;
  }

  @GetMapping("/api/portal")
  PortalDocument home(HttpServletRequest request, @RequestParam(required = false) String version) {
    return portal.open(label(request), version, null).orElseThrow(DomainException::notFound);
  }

  @GetMapping("/api/portal/pages/{slug}")
  PortalDocument page(
      HttpServletRequest request,
      @PathVariable String slug,
      @RequestParam(required = false) String version) {
    return portal.open(label(request), version, slug).orElseThrow(DomainException::notFound);
  }

  private static String label(HttpServletRequest request) {
    if (!HostFilter.PORTAL.equals(request.getAttribute(HostFilter.SURFACE))) {
      throw DomainException.notFound();
    }
    Object label = request.getAttribute(HostFilter.LABEL);
    if (!(label instanceof String text) || text.isBlank()) {
      throw DomainException.notFound();
    }
    return text;
  }
}
