package faircopy.identity;

public final class Names {

  private Names() {}

  public static String required(String raw, String message) {
    return required(raw, message, message);
  }

  public static String required(String raw, String blankMessage, String lengthMessage) {
    if (raw == null || raw.isBlank()) {
      throw DomainException.invalid(blankMessage);
    }
    String trimmed = raw.trim();
    if (trimmed.length() > 80 || trimmed.chars().anyMatch(Character::isISOControl)) {
      throw DomainException.invalid(lengthMessage);
    }
    return trimmed;
  }
}
