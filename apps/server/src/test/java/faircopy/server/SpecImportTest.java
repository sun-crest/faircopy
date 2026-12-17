package faircopy.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** OpenAPI 导入：整次拒绝、只改该规格草稿、分组按导航策略生成、发布冻结副本、跨组织拒绝。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("api")
@Testcontainers
class SpecImportTest {

  @Container
  static PostgreSQLContainer postgres =
      new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"));

  @DynamicPropertySource
  static void datasource(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", postgres::getJdbcUrl);
    registry.add("spring.datasource.username", postgres::getUsername);
    registry.add("spring.datasource.password", postgres::getPassword);
    registry.add("FAIRCOPY_PLATFORM_HOST", () -> "localhost");
    registry.add("FAIRCOPY_PARENT_DOMAIN", () -> "localhost");
  }

  @Autowired MockMvc mvc;
  @Autowired JdbcTemplate jdbc;

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String PETS =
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
            description: All the pets
            tags: [pets]
            responses:
              "200":
                description: ok
          post:
            operationId: createPet
            summary: Create a pet
            tags: [pets]
            responses:
              "200":
                description: ok
        /pets/{id}:
          get:
            operationId: getPet
            summary: Get one pet
            tags: [pets]
            parameters:
              - name: id
                in: path
                required: true
                schema:
                  type: string
            responses:
              "200":
                description: ok
      """;

  private static final String PETS_V2 =
      """
      openapi: 3.0.3
      info:
        title: Pets 2
        version: 2.0.0
      paths:
        /pets:
          get:
            operationId: listPets
            summary: List pets again
            tags: [pets]
            responses:
              "200":
                description: ok
        /toys:
          get:
            operationId: listToys
            summary: List toys
            tags: [toys]
            responses:
              "200":
                description: ok
      """;

  private static final String TOYS =
      """
      openapi: 3.0.3
      info:
        title: Toys
        version: 1.0.0
      paths:
        /toys:
          get:
            operationId: listToys
            summary: List toys again
            tags: [toys]
            responses:
              "200":
                description: ok
        /toys/{id}:
          get:
            operationId: getToy
            summary: Get a toy
            tags: [toys]
            parameters:
              - name: id
                in: path
                required: true
                schema:
                  type: string
            responses:
              "200":
                description: ok
      """;

  private static final String ZOO_FIRST =
      """
      openapi: 3.0.3
      info:
        title: Zoo
        version: 1.0.0
      paths:
        /pets:
          get:
            operationId: listPets
            summary: List pets
            tags: [pets]
            responses:
              "200":
                description: ok
        /birds:
          get:
            operationId: listBirds
            summary: List birds
            tags: [birds]
            responses:
              "200":
                description: ok
      """;

  private static final String ZOO_SECOND =
      """
      openapi: 3.0.3
      info:
        title: Zoo 2
        version: 2.0.0
      paths:
        /pets:
          get:
            operationId: listPets
            summary: List pets
            tags: [pets]
            responses:
              "200":
                description: ok
        /toads:
          get:
            operationId: listToads
            summary: List toads
            tags: [toads]
            responses:
              "200":
                description: ok
      """;

  private static final String DETAILED_PETS =
      """
      openapi: 3.0.3
      info:
        title: Detailed Pets
        version: 1.0.0
      paths:
        /pets/{petId}:
          parameters:
            - $ref: "#/components/parameters/PetId"
          get:
            tags: [pets]
            operationId: getPet
            summary: 查询宠物
            description: 按 ID 查询宠物详情。
            parameters:
              - name: include
                in: query
                required: false
                description: 附加信息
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
          put:
            tags: [pets]
            operationId: updatePet
            summary: 更新宠物
            description: 覆盖更新宠物。
            requestBody:
              required: true
              description: 更新内容
              content:
                application/json:
                  schema:
                    $ref: "#/components/schemas/PetUpdate"
                  example:
                    name: 小黑
            responses:
              "204":
                description: 已更新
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
            description: 资源不存在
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
          Error:
            type: object
            required: [message]
            properties:
              message:
                type: string
      """;

  private static final String DETAILED_PETS_NEXT =
      """
      openapi: 3.0.3
      info:
        title: Detailed Pets
        version: 2.0.0
      paths:
        /pets/{petId}:
          parameters:
            - $ref: "#/components/parameters/PetId"
          get:
            tags: [pets]
            operationId: getPet
            summary: 查询宠物
            description: 按 ID 查询宠物详情（新版）。
            parameters:
              - name: include
                in: query
                required: true
                description: 必须包含附加信息
                schema:
                  type: string
            responses:
              "200":
                description: 宠物详情新版
                content:
                  application/json:
                    schema:
                      $ref: "#/components/schemas/Pet"
                    example:
                      id: 2
                      name: 小黑
          put:
            tags: [pets]
            operationId: updatePet
            summary: 更新宠物
            requestBody:
              required: false
              content:
                application/json:
                  schema:
                    $ref: "#/components/schemas/PetUpdate"
            responses:
              "204":
                description: 已更新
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
          PetUpdate:
            type: object
            required: [name]
            properties:
              name:
                type: string
      """;

  @Test
  void portalReturnsFrozenOperationParametersRequestBodyResponsesAndExamples() throws Exception {
    String cookie = register("Dora", "Org D");
    String project = createProject(cookie, "Detailed", "detailed-api");
    String version = createVersion(cookie, project, "v1");
    String specId = json(importSpec(cookie, project, version, DETAILED_PETS, null), "specId");
    UUID orgId = orgIdOfCookie(cookie);
    UUID petsGroup = groupNode(orgId, uuid(specId), "pets");

    assertThat(
            jdbc.queryForObject(
                "select detail_json from operation_draft where spec_id = ? and method = 'GET'",
                String.class,
                uuid(specId)))
        .contains("\"parameters\"")
        .contains("\"responses\"");

    publish(cookie, project, version);
    mvc.perform(
            put("/api/projects/"
                    + project
                    + "/versions/"
                    + version
                    + "/pages/"
                    + petsGroup
                    + "/visibility")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"public\"}"))
        .andExpect(status().isNoContent());
    setLatest(cookie, project, version);

    JsonNode group = portalGroup("detailed-api.localhost");
    assertThat(group.path("title").asString()).isEqualTo("pets");
    JsonNode operations = group.path("operations");
    assertThat(operations).hasSize(2);

    JsonNode getPet = operations.get(0);
    assertThat(getPet.path("method").asString()).isEqualTo("GET");
    assertThat(getPet.path("parameters")).hasSize(2);
    JsonNode petId = getPet.path("parameters").get(0);
    assertThat(petId.path("name").asString()).isEqualTo("petId");
    assertThat(petId.path("in").asString()).isEqualTo("path");
    assertThat(petId.path("required").asBoolean()).isTrue();
    assertThat(petId.path("description").asString()).isEqualTo("宠物 ID");
    assertThat(petId.path("type").asString()).isEqualTo("integer (int64)");
    JsonNode include = getPet.path("parameters").get(1);
    assertThat(include.path("name").asString()).isEqualTo("include");
    assertThat(include.path("in").asString()).isEqualTo("query");
    assertThat(include.path("required").asBoolean()).isFalse();
    assertThat(include.path("type").asString()).isEqualTo("string");

    JsonNode responses = getPet.path("responses");
    assertThat(responses).hasSize(2);
    JsonNode ok = responses.get(0);
    assertThat(ok.path("status").asString()).isEqualTo("200");
    assertThat(ok.path("description").asString()).isEqualTo("宠物详情");
    JsonNode okContent = ok.path("contents").get(0);
    assertThat(okContent.path("mediaType").asString()).isEqualTo("application/json");
    assertThat(okContent.path("schemaType").asString()).isEqualTo("Pet");
    assertThat(okContent.path("example").asString()).contains("\"name\"").contains("小白");
    JsonNode fields = okContent.path("fields");
    assertThat(fields).hasSize(3);
    assertThat(fields.get(0).path("name").asString()).isEqualTo("id");
    assertThat(fields.get(0).path("type").asString()).isEqualTo("integer (int64)");
    assertThat(fields.get(0).path("required").asBoolean()).isTrue();
    assertThat(fields.get(1).path("name").asString()).isEqualTo("name");
    assertThat(fields.get(1).path("required").asBoolean()).isTrue();
    assertThat(fields.get(2).path("name").asString()).isEqualTo("owner");
    assertThat(fields.get(2).path("type").asString()).isEqualTo("Owner");
    assertThat(fields.get(2).path("required").asBoolean()).isFalse();

    JsonNode missing = responses.get(1);
    assertThat(missing.path("status").asString()).isEqualTo("404");
    assertThat(missing.path("description").asString()).isEqualTo("资源不存在");
    assertThat(missing.path("contents").get(0).path("schemaType").asString()).isEqualTo("Error");

    JsonNode put = operations.get(1);
    assertThat(put.path("method").asString()).isEqualTo("PUT");
    JsonNode requestBody = put.path("requestBody");
    assertThat(requestBody.path("required").asBoolean()).isTrue();
    assertThat(requestBody.path("description").asString()).isEqualTo("更新内容");
    JsonNode updateContent = requestBody.path("contents").get(0);
    assertThat(updateContent.path("schemaType").asString()).isEqualTo("PetUpdate");
    assertThat(updateContent.path("example").asString()).contains("小黑");
    JsonNode updateFields = updateContent.path("fields");
    assertThat(updateFields).hasSize(2);
    assertThat(updateFields.get(0).path("name").asString()).isEqualTo("name");
    assertThat(updateFields.get(0).path("required").asBoolean()).isTrue();
    assertThat(updateFields.get(1).path("name").asString()).isEqualTo("status");
    assertThat(updateFields.get(1).path("required").asBoolean()).isFalse();
    assertThat(put.path("responses").get(0).path("status").asString()).isEqualTo("204");
    assertThat(put.path("responses").get(0).path("contents")).isEmpty();

    // 再导入只改草稿详情，门户继续返回已冻结快照
    importSpec(cookie, project, version, DETAILED_PETS_NEXT, specId);
    assertThat(
            jdbc.queryForObject(
                "select detail_json from operation_draft where spec_id = ? and method = 'GET'",
                String.class,
                uuid(specId)))
        .contains("必须包含附加信息");
    JsonNode frozen = portalGroup("detailed-api.localhost");
    assertThat(frozen.path("operations").get(0).path("description").asString())
        .isEqualTo("按 ID 查询宠物详情。");
    assertThat(
            frozen.path("operations").get(0).path("parameters").get(1).path("required").asBoolean())
        .isFalse();

    publish(cookie, project, version);
    JsonNode republished = portalGroup("detailed-api.localhost");
    JsonNode nextGet = republished.path("operations").get(0);
    assertThat(nextGet.path("description").asString()).isEqualTo("按 ID 查询宠物详情（新版）。");
    assertThat(nextGet.path("parameters").get(1).path("required").asBoolean()).isTrue();
    assertThat(nextGet.path("parameters").get(1).path("description").asString())
        .isEqualTo("必须包含附加信息");
    assertThat(nextGet.path("responses").get(0).path("description").asString()).isEqualTo("宠物详情新版");
    assertThat(nextGet.path("responses").get(0).path("contents").get(0).path("example").asString())
        .contains("小黑");
    assertThat(
            republished.path("operations").get(1).path("requestBody").path("required").asBoolean())
        .isFalse();
  }

  @Test
  void invalidOpenApiIsRejectedWithoutPartialData() throws Exception {
    String cookie = register("Han", "Org H");
    String project = createProject(cookie, "Reject", "reject-co");
    String version = createVersion(cookie, project, "v1");

    MvcResult result = importSpec(cookie, project, version, "openapi: [", null);
    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentAsString()).contains("invalid");

    UUID orgId = orgIdOfCookie(cookie);
    assertThat(one("select count(*) from spec where org_id = ?", orgId)).isZero();
    assertThat(one("select count(*) from node where org_id = ? and kind = 'api_group'", orgId))
        .isZero();
    assertThat(one("select count(*) from operation_draft where org_id = ?", orgId)).isZero();
  }

  @Test
  void aFailedWriteRollsBackTheWholeImport() throws Exception {
    String cookie = register("Iva", "Org I");
    String project = createProject(cookie, "Rollback", "rollback-spec");
    String version = createVersion(cookie, project, "v1");
    jdbc.execute(
        """
        create or replace function faircopy_fail_operation() returns trigger
        language plpgsql as $$
        begin
          raise exception 'operation failed';
        end $$
        """);
    jdbc.execute(
        """
        create trigger faircopy_fail_operation
        before insert on operation_draft
        for each row execute function faircopy_fail_operation()
        """);
    try {
      MvcResult result = importSpec(cookie, project, version, PETS, null);
      assertThat(result.getResponse().getStatus()).isEqualTo(500);
    } finally {
      jdbc.execute("drop trigger if exists faircopy_fail_operation on operation_draft");
      jdbc.execute("drop function if exists faircopy_fail_operation()");
    }
    UUID orgId = orgIdOfCookie(cookie);
    assertThat(one("select count(*) from spec where org_id = ?", orgId)).isZero();
    assertThat(one("select count(*) from node where org_id = ? and kind = 'api_group'", orgId))
        .isZero();
    assertThat(one("select count(*) from operation_draft where org_id = ?", orgId)).isZero();
  }

  @Test
  void importingAgainWithTheSameIdOnlyReplacesTheDraftUntilPublishingFreezesIt() throws Exception {
    String cookie = register("Jon", "Org J");
    String project = createProject(cookie, "Pets Docs", "pets-docs");
    String version = createVersion(cookie, project, "v1");
    UUID orgId = orgIdOfCookie(cookie);

    String specId = json(importSpec(cookie, project, version, PETS, null), "specId");
    assertThat(one("select count(*) from spec where org_id = ?", orgId)).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select published_document from spec where id = ?", String.class, uuid(specId)))
        .isNull();
    assertThat(one("select count(*) from operation_draft where org_id = ?", orgId)).isEqualTo(3);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from node where org_id = ? and kind = 'api_group'",
                Integer.class,
                orgId))
        .isEqualTo(1);

    publish(cookie, project, version);
    assertThat(
            jdbc.queryForObject(
                "select published_document from spec where id = ?", String.class, uuid(specId)))
        .isEqualTo(PETS);
    assertThat(one("select count(*) from operation_snapshot where org_id = ?", orgId)).isEqualTo(3);

    importSpec(cookie, project, version, PETS_V2, specId);
    assertThat(one("select count(*) from spec where org_id = ?", orgId)).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select draft_document from spec where id = ?", String.class, uuid(specId)))
        .isEqualTo(PETS_V2);
    assertThat(
            jdbc.queryForObject(
                "select published_document from spec where id = ?", String.class, uuid(specId)))
        .isEqualTo(PETS);
    assertThat(one("select count(*) from operation_draft where org_id = ?", orgId)).isEqualTo(2);
    assertThat(one("select count(*) from operation_snapshot where org_id = ?", orgId)).isEqualTo(3);
    String frozen =
        jdbc.queryForObject(
            "select summary from operation_snapshot where org_id = ? and path = '/pets' and method = 'GET'",
            String.class,
            orgId);
    assertThat(frozen).isEqualTo("List pets");
  }

  @Test
  void aVersionCanHoldSeveralSpecsAndReimportOnlyTouchesItsOwn() throws Exception {
    String cookie = register("Ken", "Org K");
    String project = createProject(cookie, "Many", "many-specs");
    String version = createVersion(cookie, project, "v1");
    String petsId = json(importSpec(cookie, project, version, PETS, null), "specId");
    String toysId = json(importSpec(cookie, project, version, TOYS, null), "specId");
    UUID orgId = orgIdOfCookie(cookie);
    assertThat(one("select count(*) from spec where org_id = ?", orgId)).isEqualTo(2);

    importSpec(cookie, project, version, PETS_V2, petsId);
    assertThat(
            jdbc.queryForObject(
                "select draft_document from spec where id = ?", String.class, uuid(petsId)))
        .isEqualTo(PETS_V2);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from operation_draft where spec_id = ?",
                Integer.class,
                uuid(toysId)))
        .isEqualTo(2);
    String listed =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/specs")
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(listed).contains("Pets 2").contains("Toys").contains("\"operationCount\":2");
  }

  @Test
  void byTagGroupsKeepNodeIdAndVisibilityAndOnlySoftDeleteLostTags() throws Exception {
    String cookie = register("Liu", "Org L");
    String project = createProject(cookie, "Zoo", "zoo-co");
    String version = createVersion(cookie, project, "v1");
    UUID orgId = orgIdOfCookie(cookie);

    String specId = json(importSpec(cookie, project, version, ZOO_FIRST, null), "specId");
    UUID petsGroup = groupNode(orgId, uuid(specId), "pets");
    UUID birdsGroup = groupNode(orgId, uuid(specId), "birds");
    mvc.perform(
            put("/api/projects/"
                    + project
                    + "/versions/"
                    + version
                    + "/pages/"
                    + petsGroup
                    + "/visibility")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"public\"}"))
        .andExpect(status().isNoContent());
    jdbc.update("update node_draft set sort = 42 where node_id = ?", petsGroup);

    importSpec(cookie, project, version, ZOO_SECOND, specId);
    UUID petsAgain = groupNode(orgId, uuid(specId), "pets");
    UUID toadsGroup = groupNode(orgId, uuid(specId), "toads");
    assertThat(petsAgain).isEqualTo(petsGroup);
    assertThat(
            jdbc.queryForObject(
                "select visibility from node where id = ?", String.class, petsGroup))
        .isEqualTo("public");
    assertThat(
            jdbc.queryForObject(
                "select sort from node_draft where node_id = ?", Integer.class, petsGroup))
        .isEqualTo(42);
    assertThat(
            jdbc.queryForObject(
                "select removed_at from node_draft where node_id = ?",
                java.sql.Timestamp.class,
                birdsGroup))
        .isNotNull();
    assertThat(
            jdbc.queryForObject(
                "select visibility from node where id = ?", String.class, toadsGroup))
        .isEqualTo("internal");
    assertThat(
            jdbc.queryForObject(
                "select removed_at from node_draft where node_id = ?",
                java.sql.Timestamp.class,
                toadsGroup))
        .isNull();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from operation_draft where spec_id = ?",
                Integer.class,
                uuid(specId)))
        .isEqualTo(2);
  }

  @Test
  void wholeSpecPolicyCreatesOneGroupForTheWholeSpec() throws Exception {
    String cookie = register("Min", "Org M");
    String project = createProject(cookie, "Whole", "whole-co");
    String version = createVersion(cookie, project, "v1");
    UUID orgId = orgIdOfCookie(cookie);
    jdbc.update("update project set nav_policy = 'whole_spec' where id = ?", uuid(project));

    String specId = json(importSpec(cookie, project, version, PETS, null), "specId");
    UUID wholeGroup = groupNodeWithoutTag(orgId, uuid(specId));
    assertThat(one("select count(*) from node where org_id = ? and kind = 'api_group'", orgId))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from operation_draft where spec_id = ? and node_id = ?",
                Integer.class,
                uuid(specId),
                wholeGroup))
        .isEqualTo(3);

    importSpec(cookie, project, version, PETS_V2, specId);
    assertThat(groupNodeWithoutTag(orgId, uuid(specId))).isEqualTo(wholeGroup);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from operation_draft where spec_id = ?",
                Integer.class,
                uuid(specId)))
        .isEqualTo(2);
  }

  @Test
  void portalShowsOnlyPublishedPublicGroupsAndFrozenOperations() throws Exception {
    String cookie = register("Nina", "Org N");
    String project = createProject(cookie, "Api Docs", "api-docs");
    String version = createVersion(cookie, project, "v1");
    String specId = json(importSpec(cookie, project, version, PETS, null), "specId");
    UUID orgId = orgIdOfCookie(cookie);
    UUID petsGroup = groupNode(orgId, uuid(specId), "pets");

    MvcResult before =
        mvc.perform(get("/api/portal").header("Host", "api-docs.localhost")).andReturn();
    assertThat(before.getResponse().getStatus()).isEqualTo(404);

    publish(cookie, project, version);
    mvc.perform(
            put("/api/projects/"
                    + project
                    + "/versions/"
                    + version
                    + "/pages/"
                    + petsGroup
                    + "/visibility")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"public\"}"))
        .andExpect(status().isNoContent());
    setLatest(cookie, project, version);

    String home =
        mvc.perform(get("/api/portal").header("Host", "api-docs.localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(home).contains("pets").contains("GET").contains("/pets").contains("List pets");

    importSpec(cookie, project, version, PETS_V2, specId);
    String beforeRepublish =
        mvc.perform(get("/api/portal/pages/pets").header("Host", "api-docs.localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(beforeRepublish).contains("List pets").doesNotContain("List pets again");
    publish(cookie, project, version);
    String afterRepublish =
        mvc.perform(get("/api/portal/pages/pets").header("Host", "api-docs.localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(afterRepublish).contains("List pets again").doesNotContain("/toys");

    importSpec(cookie, project, version, TOYS, null);
    publish(cookie, project, version);
    String withInternalGroup =
        mvc.perform(get("/api/portal").header("Host", "api-docs.localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(withInternalGroup).contains("pets").doesNotContain("toys").doesNotContain("/toys");
  }

  @Test
  void organizationBCannotImportIntoOrganizationAProject() throws Exception {
    String cookieA = register("Otto", "Org O");
    String projectA = createProject(cookieA, "Alpha API", "alpha-api");
    String versionA = createVersion(cookieA, projectA, "v1");
    String specInA = json(importSpec(cookieA, projectA, versionA, PETS, null), "specId");
    String cookieB = register("Pia", "Org P");

    MvcResult denied = importSpec(cookieB, projectA, versionA, PETS, null);
    assertThat(denied.getResponse().getStatus()).isEqualTo(404);
    MvcResult deniedPreview =
        mvc.perform(
                post("/api/projects/" + projectA + "/versions/" + versionA + "/specs/preview")
                    .cookie(session(cookieB))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"document\":" + jsonText(PETS) + "}"))
            .andReturn();
    assertThat(deniedPreview.getResponse().getStatus()).isEqualTo(404);
    assertThat(deniedPreview.getResponse().getContentAsString())
        .isEqualTo(denied.getResponse().getContentAsString());

    String cookieC = register("Quin", "Org Q");
    String projectC = createProject(cookieC, "Gamma API", "gamma-api");
    String versionC = createVersion(cookieC, projectC, "v1");
    MvcResult foreignSpecId = importSpec(cookieC, projectC, versionC, PETS, specInA);
    assertThat(foreignSpecId.getResponse().getStatus()).isEqualTo(404);
  }

  @Test
  void onlyEditorsAndProjectAdminsCanImport() throws Exception {
    String cookie = register("Rex", "Org R");
    String project = createProject(cookie, "Roles", "roles-co");
    String version = createVersion(cookie, project, "v1");
    UUID orgId = orgIdOfCookie(cookie);
    UUID userId = userId(cookie);

    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgId,
        uuid(project),
        userId);
    MvcResult reader = importSpec(cookie, project, version, PETS, null);
    assertThat(reader.getResponse().getStatus()).isEqualTo(403);

    jdbc.update(
        """
        insert into project_membership (org_id, project_id, user_id, role)
        values (?, ?, ?, 'editor')
        """,
        orgId,
        uuid(project),
        userId);
    assertThat(importSpec(cookie, project, version, PETS, null).getResponse().getStatus())
        .isEqualTo(200);
  }

  @Test
  void publishingV2LeavesV1SpecCopyUntouched() throws Exception {
    String cookie = register("Sam", "Org S");
    String project = createProject(cookie, "Twin", "twin-spec");
    String v1 = createVersion(cookie, project, "v1");
    String specV1 = json(importSpec(cookie, project, v1, PETS, null), "specId");
    publish(cookie, project, v1);
    String v2 = createVersion(cookie, project, "v2");
    String specV2 = json(importSpec(cookie, project, v2, PETS_V2, null), "specId");

    UUID versionOne = uuid(v1);
    UUID projectId = uuid(project);
    jdbc.execute(
        """
        create or replace function faircopy_reject_v1() returns trigger
        language plpgsql as $$
        declare
          vid uuid;
        begin
          if tg_table_name = 'product_version' then
            if tg_op = 'DELETE' then vid := old.id; else vid := new.id; end if;
          else
            if tg_op = 'DELETE' then vid := old.version_id; else vid := new.version_id; end if;
          end if;
          if vid = '%s'::uuid then
            raise exception 'touched v1';
          end if;
          if tg_op = 'DELETE' then return old; end if;
          return new;
        end $$
        """
            .formatted(versionOne));
    for (String table :
        new String[] {
          "node", "node_draft", "node_snapshot", "spec", "operation_draft", "operation_snapshot"
        }) {
      jdbc.execute(
          "create trigger faircopy_reject_v1 before insert or update or delete on "
              + table
              + " for each row execute function faircopy_reject_v1()");
    }
    jdbc.execute(
        """
        create trigger faircopy_reject_v1_version
        before insert or update or delete on product_version
        for each row execute function faircopy_reject_v1()
        """);
    try {
      publish(cookie, project, v2);
    } finally {
      for (String table :
          new String[] {
            "node", "node_draft", "node_snapshot", "spec", "operation_draft", "operation_snapshot"
          }) {
        jdbc.execute("drop trigger if exists faircopy_reject_v1 on " + table);
      }
      jdbc.execute("drop trigger if exists faircopy_reject_v1_version on product_version");
      jdbc.execute("drop function if exists faircopy_reject_v1()");
    }
    assertThat(
            jdbc.queryForObject(
                "select published_document from spec where id = ?", String.class, uuid(specV1)))
        .isEqualTo(PETS);
    assertThat(
            jdbc.queryForObject(
                "select draft_document from spec where id = ?", String.class, uuid(specV2)))
        .isEqualTo(PETS_V2);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from operation_snapshot where org_id = ? and spec_id = ?",
                Integer.class,
                orgIdOfCookie(cookie),
                uuid(specV1)))
        .isEqualTo(3);
  }

  @Test
  void externalPathRefsAreRejectedWithoutTouchingTheFileSystem() throws Exception {
    String cookie = register("Uma", "Org U");
    String project = createProject(cookie, "Refs", "refs-co");
    String version = createVersion(cookie, project, "v1");
    MvcResult result =
        importSpec(
            cookie,
            project,
            version,
            """
            openapi: 3.0.3
            info:
              title: Pets
              version: 1.0.0
            paths:
              /local:
                $ref: '/etc/passwd'
            """,
            null);
    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentAsString()).contains("不支持引用外部文件");
    assertThat(result.getResponse().getContentAsString()).doesNotContain("root:");
    UUID orgId = orgIdOfCookie(cookie);
    assertThat(one("select count(*) from spec where org_id = ?", orgId)).isZero();
  }

  @Test
  void chineseTagsFallBackToFixedSlugsAndImportSucceeds() throws Exception {
    String cookie = register("Vera", "Org V");
    String project = createProject(cookie, "中文", "zh-co");
    String version = createVersion(cookie, project, "v1");
    MvcResult result =
        importSpec(
            cookie,
            project,
            version,
            """
            openapi: 3.0.3
            info:
              title: 宠物店
              version: 1.0.0
            paths:
              /pets:
                get:
                  operationId: listPets
                  summary: 宠物列表
                  tags: [宠物]
                  responses:
                    "200":
                      description: ok
              /fish:
                get:
                  operationId: listFish
                  summary: 鱼类列表
                  tags: [鱼类]
                  responses:
                    "200":
                      description: ok
            """,
            null);
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    UUID orgId = orgIdOfCookie(cookie);
    assertThat(one("select count(*) from spec where org_id = ?", orgId)).isEqualTo(1);
    String body = result.getResponse().getContentAsString();
    assertThat(body).contains("宠物店").contains("\"operationCount\":2");
    List<String> slugs =
        jdbc.queryForList(
            "select nd.slug from node_draft nd join node n on n.id = nd.node_id"
                + " where n.org_id = ? and n.kind = 'api_group' order by nd.sort",
            String.class,
            orgId);
    assertThat(slugs).containsExactly("group", "group-2");
  }

  @Test
  void pageUpdateOnAGroupNodeIsNotFoundAndDoesNotWrite() throws Exception {
    String cookie = register("Will", "Org W");
    String project = createProject(cookie, "Guard", "guard-co");
    String version = createVersion(cookie, project, "v1");
    String specId = json(importSpec(cookie, project, version, PETS, null), "specId");
    UUID orgId = orgIdOfCookie(cookie);
    UUID group = groupNode(orgId, uuid(specId), "pets");
    String title =
        jdbc.queryForObject("select title from node_draft where node_id = ?", String.class, group);
    String slug =
        jdbc.queryForObject("select slug from node_draft where node_id = ?", String.class, group);

    MvcResult result =
        mvc.perform(
                put("/api/projects/" + project + "/versions/" + version + "/pages/" + group)
                    .cookie(session(cookie))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"Hacked\",\"slug\":\"hacked\",\"body\":\"bod\"}"))
            .andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(
            jdbc.queryForObject(
                "select title from node_draft where node_id = ?", String.class, group))
        .isEqualTo(title);
    assertThat(
            jdbc.queryForObject(
                "select slug from node_draft where node_id = ?", String.class, group))
        .isEqualTo(slug);
  }

  @Test
  void versionsListGroupsAndThePortalShowsThemOnlyAfterPublicAndPublish() throws Exception {
    String cookie = register("Xan", "Org X");
    String project = createProject(cookie, "Versions", "versions-co");
    String version = createVersion(cookie, project, "v1");
    String specId = json(importSpec(cookie, project, version, PETS, null), "specId");
    UUID orgId = orgIdOfCookie(cookie);
    UUID petsGroup = groupNode(orgId, uuid(specId), "pets");

    // 编辑者看到的版本读模型包含这个分组
    String writerVersion =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version)
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(writerVersion).contains("\"access\":\"draft\"").contains("\"pets\"");

    // 不公开时门户 404
    MvcResult before =
        mvc.perform(get("/api/portal").header("Host", "versions-co.localhost")).andReturn();
    assertThat(before.getResponse().getStatus()).isEqualTo(404);

    mvc.perform(
            put("/api/projects/"
                    + project
                    + "/versions/"
                    + version
                    + "/pages/"
                    + petsGroup
                    + "/visibility")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"public\"}"))
        .andExpect(status().isNoContent());
    publish(cookie, project, version);
    setLatest(cookie, project, version);

    // 公开并发布后，门户返回该分组的操作
    String home =
        mvc.perform(get("/api/portal").header("Host", "versions-co.localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(home).contains("pets").contains("List pets");

    // 内部读者在版本页能看到已发布的分组（公开和内部都返回，门户是否可见由可见性过滤）
    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgId,
        uuid(project),
        userId(cookie));
    String readerVersion =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version)
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(readerVersion).contains("\"access\":\"published\"").contains("\"pets\"");
  }

  @Test
  void specsListExposesUpdatedAtAndReimportRefreshesIt() throws Exception {
    String cookie = register("Zed", "Org Z");
    String project = createProject(cookie, "Updated", "specs-updated");
    String version = createVersion(cookie, project, "v1");
    String specId = json(importSpec(cookie, project, version, PETS, null), "specId");

    JsonNode listed = listSpecs(cookie, project, version);
    assertThat(listed).hasSize(1);
    String initialUpdatedAt = listed.get(0).path("updatedAt").asString();
    assertThat(initialUpdatedAt).isNotBlank();
    OffsetDateTime storedInitial =
        jdbc.queryForObject(
            "select updated_at from spec where id = ?", OffsetDateTime.class, uuid(specId));
    assertThat(OffsetDateTime.parse(initialUpdatedAt).toInstant())
        .isEqualTo(storedInitial.toInstant());

    OffsetDateTime earlier = OffsetDateTime.parse("2024-01-01T00:00:00Z");
    jdbc.update("update spec set updated_at = ? where id = ?", earlier, uuid(specId));
    importSpec(cookie, project, version, PETS_V2, specId);

    JsonNode refreshed = listSpecs(cookie, project, version);
    assertThat(refreshed).hasSize(1);
    String updatedAt = refreshed.get(0).path("updatedAt").asString();
    assertThat(updatedAt).isNotBlank();
    OffsetDateTime stored =
        jdbc.queryForObject(
            "select updated_at from spec where id = ?", OffsetDateTime.class, uuid(specId));
    assertThat(OffsetDateTime.parse(updatedAt).toInstant()).isEqualTo(stored.toInstant());
    assertThat(OffsetDateTime.parse(updatedAt)).isAfter(earlier);
    assertThat(refreshed.get(0).path("label").asString()).isEqualTo("Pets 2");
    assertThat(refreshed.get(0).path("operationCount").asInt()).isEqualTo(2);
  }

  @Test
  void switchingNavPolicyLeavesDraftsAloneUntilTheNextImportReappliesIt() throws Exception {
    String cookie = register("Yan", "Org Y");
    String project = createProject(cookie, "Policy", "policy-co");
    String version = createVersion(cookie, project, "v1");
    String specId = json(importSpec(cookie, project, version, PETS, null), "specId");
    UUID orgId = orgIdOfCookie(cookie);
    UUID petsGroup = groupNode(orgId, uuid(specId), "pets");
    jdbc.update("update node_draft set sort = 7 where node_id = ?", petsGroup);

    mvc.perform(
            put("/api/projects/" + project + "/nav-policy")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"policy\":\"whole_spec\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(
            put("/api/projects/" + project + "/nav-policy")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"policy\":\"bogus\"}"))
        .andExpect(status().isBadRequest());

    // 只改策略这一列，已有分组、排序、删除标记都不动
    assertThat(one("select count(*) from node where org_id = ? and kind = 'api_group'", orgId))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select removed_at from node_draft where node_id = ?",
                java.sql.Timestamp.class,
                petsGroup))
        .isNull();
    assertThat(
            jdbc.queryForObject(
                "select sort from node_draft where node_id = ?", Integer.class, petsGroup))
        .isEqualTo(7);

    // 下一次导入才按新策略重建：旧 tag 分组被标删除，出现整份一组的节点（api_tag 为 null）
    importSpec(cookie, project, version, PETS_V2, specId);
    assertThat(one("select count(*) from node where org_id = ? and kind = 'api_group'", orgId))
        .isEqualTo(2);
    assertThat(
            jdbc.queryForObject(
                "select removed_at from node_draft where node_id = ?",
                java.sql.Timestamp.class,
                petsGroup))
        .isNotNull();
    UUID whole = groupNodeWithoutTag(orgId, uuid(specId));
    assertThat(jdbc.queryForObject("select api_tag from node where id = ?", String.class, whole))
        .isNull();

    // 切回 by_tag 再导入：pets 分组重新启用，节点 id 保持原来的
    mvc.perform(
            put("/api/projects/" + project + "/nav-policy")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"policy\":\"by_tag\"}"))
        .andExpect(status().isNoContent());
    importSpec(cookie, project, version, PETS, specId);
    assertThat(groupNode(orgId, uuid(specId), "pets")).isEqualTo(petsGroup);
    assertThat(
            jdbc.queryForObject(
                "select removed_at from node_draft where node_id = ?",
                java.sql.Timestamp.class,
                petsGroup))
        .isNull();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from operation_draft where spec_id = ? and node_id = ?",
                Integer.class,
                uuid(specId),
                petsGroup))
        .isEqualTo(3);
  }

  private JsonNode portalGroup(String host) throws Exception {
    JsonNode body =
        JSON.readTree(
            mvc.perform(get("/api/portal").header("Host", host))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    return body.path("group");
  }

  private MvcResult importSpec(
      String cookie, String project, String version, String document, String specId)
      throws Exception {
    return mvc.perform(
            post("/api/projects/" + project + "/versions/" + version + "/specs")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"document\":"
                        + jsonText(document)
                        + ",\"specId\":"
                        + (specId == null ? "null" : "\"" + specId + "\"")
                        + "}"))
        .andReturn();
  }

  private JsonNode listSpecs(String cookie, String project, String version) throws Exception {
    return JSON.readTree(
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/specs")
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString());
  }

  private UUID groupNode(UUID orgId, UUID specId, String tag) {
    return jdbc.queryForObject(
        "select id from node where org_id = ? and spec_id = ? and api_tag = ?",
        UUID.class,
        orgId,
        specId,
        tag);
  }

  private UUID groupNodeWithoutTag(UUID orgId, UUID specId) {
    return jdbc.queryForObject(
        "select id from node where org_id = ? and spec_id = ? and api_tag is null",
        UUID.class,
        orgId,
        specId);
  }

  private int one(String sql, UUID orgId) {
    return jdbc.queryForObject(sql, Integer.class, orgId);
  }

  private static String jsonText(String value) {
    StringBuilder quoted = new StringBuilder("\"");
    for (char c : value.toCharArray()) {
      switch (c) {
        case '"' -> quoted.append("\\\"");
        case '\\' -> quoted.append("\\\\");
        case '\n' -> quoted.append("\\n");
        case '\r' -> quoted.append("\\r");
        case '\t' -> quoted.append("\\t");
        default -> {
          if (c < 0x20) {
            quoted.append(String.format("\\u%04x", (int) c));
          } else {
            quoted.append(c);
          }
        }
      }
    }
    return quoted.append('"').toString();
  }

  private String register(String name, String org) throws Exception {
    String email = "user-" + UUID.randomUUID() + "@example.com";
    MvcResult result =
        mvc.perform(
                post("/api/register")
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"email":"%s","password":"password-1","displayName":"%s","organizationName":"%s"}
                        """
                            .formatted(email, name, org)))
            .andExpect(status().isOk())
            .andReturn();
    String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
    assertThat(header).isNotNull();
    return header.split(";", 2)[0].substring("fc_session=".length());
  }

  private String createProject(String cookie, String name, String host) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/projects")
                    .cookie(session(cookie))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"" + name + "\",\"hostLabel\":\"" + host + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    return json(result, "id");
  }

  private String createVersion(String cookie, String project, String label) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/projects/" + project + "/versions")
                    .cookie(session(cookie))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"label\":\"" + label + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    return json(result, "id");
  }

  private void publish(String cookie, String project, String version) throws Exception {
    mvc.perform(
            post("/api/projects/" + project + "/versions/" + version + "/publish")
                .cookie(session(cookie))
                .header("Host", "localhost"))
        .andExpect(status().isNoContent());
  }

  private void setLatest(String cookie, String project, String version) throws Exception {
    mvc.perform(
            post("/api/projects/" + project + "/latest")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"versionId\":\"" + version + "\"}"))
        .andExpect(status().isNoContent());
  }

  private static Cookie session(String id) {
    return new Cookie("fc_session", id);
  }

  private UUID orgIdOfCookie(String sessionId) {
    return jdbc.queryForObject(
        "select org_id from session where id = ?", UUID.class, UUID.fromString(sessionId));
  }

  private UUID userId(String sessionId) {
    return jdbc.queryForObject(
        "select user_id from session where id = ?", UUID.class, UUID.fromString(sessionId));
  }

  private static UUID uuid(String raw) {
    return UUID.fromString(raw);
  }

  private static String json(MvcResult result, String field) throws Exception {
    String body = result.getResponse().getContentAsString();
    String needle = "\"" + field + "\":\"";
    int start = body.indexOf(needle);
    assertThat(start).describedAs("body: " + body).isGreaterThanOrEqualTo(0);
    int from = start + needle.length();
    return body.substring(from, body.indexOf('"', from));
  }
}
