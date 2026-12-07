package faircopy.identity;

import java.util.Locale;
import java.util.regex.Pattern;

public final class Emails {

  private static final Pattern PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  private Emails() {}

  public static String normalize(String raw) {
    if (raw == null || raw.isBlank()) {
      throw DomainException.invalid("请填写邮箱");
    }
    String email = raw.trim().toLowerCase(Locale.ROOT);
    if (email.length() > 200 || !PATTERN.matcher(email).matches()) {
      throw DomainException.invalid("邮箱格式不正确");
    }
    return email;
  }
}
