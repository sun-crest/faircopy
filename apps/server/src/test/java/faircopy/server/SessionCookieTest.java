package faircopy.server;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessionCookieTest {

  @Test
  void cookieIsHttpOnlySameSiteLaxAndHostOnly() {
    String secure = SessionCookies.create(UUID.randomUUID(), true, Duration.ofDays(14)).toString();
    assertThat(secure).contains("HttpOnly");
    assertThat(secure).contains("SameSite=Lax");
    assertThat(secure).contains("Secure");
    assertThat(secure.toLowerCase()).doesNotContain("domain=");

    String local = SessionCookies.create(UUID.randomUUID(), false, Duration.ofDays(14)).toString();
    assertThat(local).contains("HttpOnly");
    assertThat(local).contains("SameSite=Lax");
    assertThat(local).doesNotContain("Secure");
    assertThat(local.toLowerCase()).doesNotContain("domain=");
  }
}
