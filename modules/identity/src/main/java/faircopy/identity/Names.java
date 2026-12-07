package faircopy.identity;

public final class Names {

  private Names() {}

  public static String required(String raw, String message) {
    if (raw == null || raw.isBlank()) {
      throw DomainException.invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.length() > 80 || trimmed.chars().anyMatch(Character::isISOControl)) {
      throw DomainException.invalid(message);
    }
    return trimmed;
  }
}
