package faircopy.spec.links;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class OperationAnchorsTest {

  @Test
  void keepsReadablePrefixAndAStableDigest() {
    assertEquals("operation-get-pets-0f8d008c", OperationAnchors.of("GET", "/pets"));
  }

  @Test
  void distinguishesPathsThatNormalizeAlike() {
    assertNotEquals(
        OperationAnchors.of("GET", "/users/{id}"), OperationAnchors.of("GET", "/users/id"));
    assertNotEquals(OperationAnchors.of("GET", "/a-b"), OperationAnchors.of("GET", "/a/b"));
  }

  @Test
  void distinguishesLongPathsThatTruncateAlike() {
    String prefix = "/" + "a".repeat(100);
    assertNotEquals(
        OperationAnchors.of("GET", prefix + "/x"), OperationAnchors.of("GET", prefix + "/y"));
  }

  @Test
  void handlesMissingMethodAndPath() {
    assertEquals("operation-operation-01ba4719", OperationAnchors.of(null, null));
    assertEquals("operation-get-bb94048e", OperationAnchors.of("GET", null));
  }
}
