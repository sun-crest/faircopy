package faircopy.identity;

import java.util.UUID;

public record UserId(UUID value) {
  public UserId {
    if (value == null) {
      throw new IllegalArgumentException("user id");
    }
  }
}
