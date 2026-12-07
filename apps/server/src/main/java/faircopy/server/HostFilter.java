package faircopy.server;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Profile("api")
@Order(Ordered.HIGHEST_PRECEDENCE)
class HostFilter extends OncePerRequestFilter {

  static final String SURFACE = "faircopy.surface";
  static final String LABEL = "faircopy.hostLabel";
  static final String WORKSPACE = "workspace";
  static final String PORTAL = "portal";
  static final String UNKNOWN = "unknown";

  private final FaircopyProperties properties;

  HostFilter(FaircopyProperties properties) {
    this.properties = properties;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String host = FaircopyProperties.hostname(headerHost(request));
    String platform = properties.getPlatformHost();
    String parent = properties.getParentDomain();
    if (!platform.isEmpty() && host.equals(platform)) {
      request.setAttribute(SURFACE, WORKSPACE);
    } else if (!parent.isEmpty()
        && host.endsWith("." + parent)
        && host.length() > parent.length() + 1) {
      request.setAttribute(SURFACE, PORTAL);
      request.setAttribute(LABEL, host.substring(0, host.length() - parent.length() - 1));
    } else {
      request.setAttribute(SURFACE, UNKNOWN);
    }
    chain.doFilter(request, response);
  }

  private static String headerHost(HttpServletRequest request) {
    String header = request.getHeader("Host");
    if (header != null && !header.isBlank()) {
      return header;
    }
    return request.getServerName();
  }
}
