package faircopy.server;

import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "faircopy")
public class FaircopyProperties {

  private String platformHost = "";
  private String parentDomain = "";
  private Session session = new Session();
  private S3 s3 = new S3();
  private Attachment attachment = new Attachment();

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

  public S3 getS3() {
    return s3;
  }

  public void setS3(S3 s3) {
    this.s3 = s3 == null ? new S3() : s3;
  }

  public Attachment getAttachment() {
    return attachment;
  }

  public void setAttachment(Attachment attachment) {
    this.attachment = attachment == null ? new Attachment() : attachment;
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

  public static final class S3 {
    private String endpoint = "";
    private String bucket = "faircopy";
    private String accessKey = "";
    private String secretKey = "";

    public String getEndpoint() {
      return endpoint == null ? "" : endpoint.trim();
    }

    public void setEndpoint(String endpoint) {
      this.endpoint = endpoint;
    }

    public String getBucket() {
      return bucket == null || bucket.isBlank() ? "faircopy" : bucket.trim();
    }

    public void setBucket(String bucket) {
      this.bucket = bucket;
    }

    public String getAccessKey() {
      return accessKey == null ? "" : accessKey;
    }

    public void setAccessKey(String accessKey) {
      this.accessKey = accessKey;
    }

    public String getSecretKey() {
      return secretKey == null ? "" : secretKey;
    }

    public void setSecretKey(String secretKey) {
      this.secretKey = secretKey;
    }

    public boolean isConfigured() {
      return !getEndpoint().isEmpty();
    }
  }

  public static final class Attachment {
    private long maxBytes = 10L * 1024 * 1024;

    public long getMaxBytes() {
      return maxBytes > 0 ? maxBytes : 10L * 1024 * 1024;
    }

    public void setMaxBytes(long maxBytes) {
      this.maxBytes = maxBytes;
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
