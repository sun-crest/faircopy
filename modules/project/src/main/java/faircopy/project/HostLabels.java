package faircopy.project;

import faircopy.identity.DomainException;
import java.util.Locale;
import java.util.regex.Pattern;

public final class HostLabels {

  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");

  private HostLabels() {}

  public static String normalize(String raw) {
    if (raw == null || raw.isBlank()) {
      throw DomainException.invalid("请填写主机标签");
    }
    String label = raw.trim().toLowerCase(Locale.ROOT);
    if (!PATTERN.matcher(label).matches()) {
      throw DomainException.invalid("主机标签只能使用小写字母、数字和连字符");
    }
    return label;
  }
}
