package faircopy.spec.links;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/** 操作在门户分组页上的稳定锚点。服务端生成，Web 直接使用，不在两边各写一套规则。 */
public final class OperationAnchors {

  private static final int MAX_LENGTH = 80;
  private static final int DIGEST_BYTES = 4;

  private OperationAnchors() {}

  public static String of(String method, String path) {
    String methodPart = method == null ? "" : method;
    String pathPart = path == null ? "" : path;
    String readable =
        (methodPart + " " + pathPart)
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("(^-+|-+$)", "");
    if (readable.isEmpty()) {
      readable = "operation";
    }
    if (readable.length() > MAX_LENGTH) {
      readable = readable.substring(0, MAX_LENGTH).replaceAll("-+$", "");
    }
    return "operation-" + readable + "-" + digest(methodPart, pathPart);
  }

  /** 可读前缀会把不同路径折成同一个值；摘要保留 method 与 path 原文，避免锚点相撞。 */
  private static String digest(String method, String path) {
    try {
      byte[] hash =
          MessageDigest.getInstance("SHA-256")
              .digest((method + "\n" + path).getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash, 0, DIGEST_BYTES);
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException(error);
    }
  }
}
