package faircopy.server;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseCookie;

final class SessionCookies {

  static final String NAME = "fc_session";

  private SessionCookies() {}

  static ResponseCookie create(UUID sessionId, boolean secure, Duration ttl) {
    return ResponseCookie.from(NAME, sessionId.toString())
        .httpOnly(true)
        .secure(secure)
        .sameSite("Lax")
        .path("/")
        .maxAge(ttl)
        .build();
  }

  static ResponseCookie clear(boolean secure) {
    return ResponseCookie.from(NAME, "")
        .httpOnly(true)
        .secure(secure)
        .sameSite("Lax")
        .path("/")
        .maxAge(0)
        .build();
  }

  static Optional<UUID> read(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
      return Optional.empty();
    }
    for (Cookie cookie : cookies) {
      if (!NAME.equals(cookie.getName())) {
        continue;
      }
      try {
        return Optional.of(UUID.fromString(cookie.getValue()));
      } catch (IllegalArgumentException error) {
        return Optional.empty();
      }
    }
    return Optional.empty();
  }
}
