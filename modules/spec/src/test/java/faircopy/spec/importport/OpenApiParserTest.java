package faircopy.spec.importport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import faircopy.spec.detail.OperationContent;
import faircopy.spec.detail.OperationParameter;
import faircopy.spec.detail.OperationResponse;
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
  void extractsParametersRequestBodyResponsesFieldsAndExamples() {
    ParsedSpec spec =
        OpenApiParser.parse(
            """
            openapi: 3.0.3
            info:
              title: Pets
              version: 1.0.0
            paths:
              /pets/{petId}:
                parameters:
                  - $ref: "#/components/parameters/PetId"
                get:
                  operationId: getPet
                  summary: Get pet
                  tags: [pets]
                  parameters:
                    - name: expand
                      in: query
                      required: false
                      description: 展开关联资源
                      schema:
                        type: string
                  responses:
                    "200":
                      description: 宠物详情
                      content:
                        application/json:
                          schema:
                            $ref: "#/components/schemas/Pet"
                          example:
                            id: 1
                            name: 小白
                    "404":
                      $ref: "#/components/responses/NotFound"
                patch:
                  operationId: updatePet
                  summary: Update pet
                  tags: [pets]
                  requestBody:
                    required: true
                    description: 要更新的字段
                    content:
                      application/json:
                        schema:
                          $ref: "#/components/schemas/PetUpdate"
                        example:
                          name: 小白
                  responses:
                    "200":
                      description: 更新成功
                      content:
                        application/json:
                          schema:
                            $ref: "#/components/schemas/Pet"
            components:
              parameters:
                PetId:
                  name: petId
                  in: path
                  required: true
                  description: 宠物 ID
                  schema:
                    type: integer
                    format: int64
              responses:
                NotFound:
                  description: 不存在
                  content:
                    application/json:
                      schema:
                        $ref: "#/components/schemas/Error"
              schemas:
                Pet:
                  type: object
                  required: [id, name]
                  properties:
                    id:
                      type: integer
                      format: int64
                    name:
                      type: string
                    owner:
                      $ref: "#/components/schemas/Owner"
                    tags:
                      type: array
                      items:
                        type: string
                Owner:
                  type: object
                  properties:
                    name:
                      type: string
                PetUpdate:
                  type: object
                  required: [name]
                  properties:
                    name:
                      type: string
                    status:
                      type: string
                      enum: [available, sold]
                Error:
                  type: object
                  properties:
                    message:
                      type: string
            """);

    assertEquals(2, spec.operations().size());
    ParsedOperation getPet = spec.operations().getFirst();
    assertEquals(2, getPet.details().parameters().size());
    OperationParameter petId = getPet.details().parameters().getFirst();
    assertEquals("petId", petId.name());
    assertEquals("path", petId.in());
    assertEquals(true, petId.required());
    assertEquals("宠物 ID", petId.description());
    assertEquals("integer (int64)", petId.type());
    OperationParameter expand = getPet.details().parameters().get(1);
    assertEquals("expand", expand.name());
    assertEquals("query", expand.in());
    assertEquals(false, expand.required());
    assertEquals("string", expand.type());

    OperationResponse ok = getPet.details().responses().getFirst();
    assertEquals("200", ok.status());
    assertEquals("宠物详情", ok.description());
    OperationContent json = ok.contents().getFirst();
    assertEquals("application/json", json.mediaType());
    assertEquals("Pet", json.schemaType());
    assertEquals(4, json.fields().size());
    assertEquals("id", json.fields().getFirst().name());
    assertEquals("integer (int64)", json.fields().getFirst().type());
    assertEquals(true, json.fields().getFirst().required());
    assertEquals("array<string>", json.fields().get(3).type());
    assertEquals(false, json.fields().get(3).required());
    assertEquals(true, json.example().contains("\"name\""));
    assertEquals(true, json.example().contains("小白"));

    OperationResponse notFound = getPet.details().responses().get(1);
    assertEquals("404", notFound.status());
    assertEquals("不存在", notFound.description());
    assertEquals("Error", notFound.contents().getFirst().schemaType());

    ParsedOperation updatePet = spec.operations().get(1);
    assertEquals(true, updatePet.details().requestBody().required());
    assertEquals("要更新的字段", updatePet.details().requestBody().description());
    OperationContent updateJson = updatePet.details().requestBody().contents().getFirst();
    assertEquals("PetUpdate", updateJson.schemaType());
    assertEquals(2, updateJson.fields().size());
    assertEquals(true, updateJson.fields().getFirst().required());
    assertEquals(false, updateJson.fields().get(1).required());
    assertEquals(true, updateJson.example().contains("小白"));
  }

  @Test
  void rejectsExternalDetailsRefsWithoutReadingTheFile() {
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
                      /pets:
                        get:
                          responses:
                            "200":
                              description: ok
                              content:
                                application/json:
                                  schema:
                                    $ref: "./pets.yaml"
                    """));
    assertTrue(error.errors().getFirst().contains("不支持引用外部文件"));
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
