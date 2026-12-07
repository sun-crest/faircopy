package faircopy.server;

import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "faircopy")
public class FaircopyProperties {

  private String platformHost = "";
  private String parentDomain = "";
  private Session session = new Session();

  public String getPlatformHost() {
    return hostname(platformHost);
  }

  public void setPlatformHost(String platformHost) {
    this.platformHost = platformHost;
  }

  public String getParentDomain() {
    return hostname(parentDomain);
  }

  public void setParentDomain(String parentDomain) {
    this.parentDomain = parentDomain;
  }

  public Session getSession() {
    return session;
  }

  public void setSession(Session session) {
    this.session = session == null ? new Session() : session;
  }

  public static final class Session {
    private boolean secure = true;
    private int ttlDays = 14;

    public boolean isSecure() {
      return secure;
    }

    public void setSecure(boolean secure) {
      this.secure = secure;
    }

    public int getTtlDays() {
      return ttlDays;
    }

    public void setTtlDays(int ttlDays) {
      this.ttlDays = ttlDays;
    }
  }

  static String hostname(String value) {
    if (value == null) {
      return "";
    }
    String host = value.trim().toLowerCase(Locale.ROOT);
    if (host.isEmpty() || host.startsWith("[")) {
      return host;
    }
    int colon = host.lastIndexOf(':');
    if (colon > 0 && host.indexOf(':') == colon) {
      return host.substring(0, colon);
    }
    return host;
  }
}
