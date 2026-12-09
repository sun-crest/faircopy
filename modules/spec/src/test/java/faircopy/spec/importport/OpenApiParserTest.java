package faircopy.spec.importport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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

  @Test
  void rejectsExternalPathRefsWithoutReadingTheReferencedFile(@TempDir Path tempDir)
      throws Exception {
    Path external = tempDir.resolve("pets.yaml");
    Files.writeString(
        external,
        """
        openapi: 3.0.3
        info:
          title: Pets
          version: 1.0.0
        paths:
          /external-pets:
            get:
              operationId: listPets
              summary: List pets
              tags: [pets]
              responses:
                "200":
                  description: ok
        """);
    OpenApiRejectedException error =
        assertThrows(
            OpenApiRejectedException.class,
            () ->
                OpenApiParser.parse(
                    """
                    openapi: 3.0.3
                    info:
                      title: Pets
                      version: 1.0.0
                    paths:
                      /local:
                        $ref: '%s'
                    """
                        .formatted(external.toAbsolutePath())));
    assertTrue(error.errors().getFirst().contains("不支持引用外部文件"));
  }

  @Test
  void neverRequestsExternalUrls() throws Exception {
    AtomicInteger hits = new AtomicInteger();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/spec.yaml",
        exchange -> {
          hits.incrementAndGet();
          byte[] body = "openapi: 3.0.3".getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    server.start();
    try {
      String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/spec.yaml";
      OpenApiRejectedException error =
          assertThrows(
              OpenApiRejectedException.class,
              () ->
                  OpenApiParser.parse(
                      """
                      openapi: 3.0.3
                      info:
                        title: Pets
                        version: 1.0.0
                      paths:
                        /remote:
                          $ref: '%s'
                      """
                          .formatted(url)));
      assertTrue(error.errors().getFirst().contains("不支持引用外部文件"));
      assertEquals(0, hits.get());
    } finally {
      server.stop(0);
    }
  }

  @Test
  void nullAndBlankTagsAreDroppedInsteadOfFailing() {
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
                  tags: [pets, null, "  ", bearer]
                  responses:
                    "200":
                      description: ok
            """);
    assertEquals(List.of("pets", "bearer"), spec.operations().getFirst().tags());
  }
}
