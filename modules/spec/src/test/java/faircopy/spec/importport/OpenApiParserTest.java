package faircopy.spec.importport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class OpenApiParserTest {

  @Test
  void readsOperationsWithoutKeepingTheParserModel() {
    ParsedSpec spec =
        OpenApiParser.parse(
            """
            openapi: 3.0.3
            info:
              title: Pets
              version: 1.0.0
            paths:
              /pets:
                get:
                  operationId: listPets
                  summary: List pets
                  description: All pets
                  tags: [pets]
                  responses:
                    "200":
                      description: ok
            """);

    assertEquals("Pets", spec.label());
    assertEquals(1, spec.operations().size());
    ParsedOperation operation = spec.operations().getFirst();
    assertEquals("GET", operation.method());
    assertEquals("/pets", operation.path());
    assertEquals("listPets", operation.operationId());
    assertEquals("List pets", operation.summary());
    assertEquals("All pets", operation.description());
    assertEquals(List.of("pets"), operation.tags());
  }

  @Test
  void rejectsAnUnreadableDocument() {
    OpenApiRejectedException error =
        assertThrows(OpenApiRejectedException.class, () -> OpenApiParser.parse("openapi: ["));
    assertEquals(false, error.errors().isEmpty());
  }
}
