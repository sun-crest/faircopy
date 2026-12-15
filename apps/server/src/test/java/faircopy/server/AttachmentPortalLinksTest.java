package faircopy.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import tools.jackson.databind.ObjectMapper;

/** 纵切 4：附件、门户外观和文档链接。附件匿名读取只看已发布且公开的引用或项目 Logo； 组织边界、草稿引用和内部引用都返回同一个不存在响应。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("api")
@Testcontainers
class AttachmentPortalLinksTest {

  private static final String S3_USER = "faircopy";
  private static final String S3_SECRET = "faircopy-secret";
  private static final String S3_BUCKET = "faircopy-test";
  private static final ObjectMapper JSON = new ObjectMapper();

  @Container
  static PostgreSQLContainer postgres =
      new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"));

  @Container
  static GenericContainer<?> minio =
      new GenericContainer<>(DockerImageName.parse("bitnamilegacy/minio:latest"))
          .withEnv("MINIO_ROOT_USER", S3_USER)
          .withEnv("MINIO_ROOT_PASSWORD", S3_SECRET)
          .withExposedPorts(9000)
          // Bitnami 脚本会先启动一个临时实例做初始化再重启；等最终 API 日志，
          // 避免健康检查在临时实例上通过后上传撞上重启。
          .waitingFor(
              Wait.forLogMessage(".*API: http://.*", 1).withStartupTimeout(Duration.ofSeconds(90)));

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", postgres::getJdbcUrl);
    registry.add("spring.datasource.username", postgres::getUsername);
    registry.add("spring.datasource.password", postgres::getPassword);
    registry.add("FAIRCOPY_PLATFORM_HOST", () -> "localhost");
    registry.add("FAIRCOPY_PARENT_DOMAIN", () -> "localhost");
    registry.add("FAIRCOPY_S3_ENDPOINT", AttachmentPortalLinksTest::s3Endpoint);
    registry.add("FAIRCOPY_S3_BUCKET", () -> S3_BUCKET);
    registry.add("FAIRCOPY_S3_ACCESS_KEY", () -> S3_USER);
    registry.add("FAIRCOPY_S3_SECRET_KEY", () -> S3_SECRET);
    registry.add("FAIRCOPY_ATTACHMENT_MAX_BYTES", () -> "4096");
  }

  @Autowired MockMvc mvc;
  @Autowired JdbcTemplate jdbc;

  private static final String LINK_SPEC =
      """
      openapi: 3.0.3
      info:
        title: Links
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
        /hidden:
          get:
            operationId: hiddenPets
            summary: Hidden op
            tags: [hidden]
            responses:
              "200":
                description: ok
      """;

  private static final String ANCHOR_SPEC =
      """
      openapi: 3.0.3
      info:
        title: Anchors
        version: 1.0.0
      paths:
        /users/{id}:
          get:
            operationId: userById
            summary: By id
            tags: [users]
            parameters:
              - name: id
                in: path
                required: true
                schema:
                  type: string
            responses:
              "200":
                description: ok
        /users/id:
          get:
            operationId: literalUser
            summary: Literal
            tags: [users]
            responses:
              "200":
                description: ok
      """;

  @Test
  void attachmentBytesFollowPublishedPublicReferencesAndTenantBoundaries() throws Exception {
    String cookie = register("Ana", "Org Att");
    String project = createProject(cookie, "Attachments", host("att"));
    String version = createVersion(cookie, project, "v1");

    String live = upload(cookie, project, "live.png", "image/png", bytes("live-bytes"));
    String inside = upload(cookie, project, "inside.png", "image/png", bytes("inside-bytes"));
    String draft = upload(cookie, project, "draft.png", "image/png", bytes("draft-bytes"));
    String upper = upload(cookie, project, "upper.png", "image/png", bytes("upper-bytes"));
    String publicOp = upload(cookie, project, "public-op.png", "image/png", bytes("public-op"));
    String internalOp =
        upload(cookie, project, "internal-op.png", "image/png", bytes("internal-op"));

    String livePage = createPage(cookie, project, version, "Live", "live", image(live));
    String insidePage = createPage(cookie, project, version, "Inside", "inside", image(inside));
    String upperPage =
        createPage(
            cookie, project, version, "Upper", "upper", image(upper.toUpperCase(Locale.ROOT)));
    String specId =
        json(importSpec(cookie, project, version, descriptionSpec(publicOp, internalOp)), "specId");
    publish(cookie, project, version);
    setVisibility(cookie, project, version, UUID.fromString(livePage), "public");
    setVisibility(cookie, project, version, UUID.fromString(insidePage), "internal");
    UUID publicGroup = groupNode(specId, "pets");
    setVisibility(cookie, project, version, publicGroup, "public");
    setVisibility(cookie, project, version, UUID.fromString(upperPage), "public");
    setVisibility(cookie, project, version, groupNode(specId, "hidden"), "internal");
    setLatest(cookie, project, version);
    createPage(cookie, project, version, "Later", "later", image(draft));

    String projectHost = hostOf(cookie, project);
    MvcResult liveRead = attachment(projectHost, live, null);
    assertThat(liveRead.getResponse().getStatus()).isEqualTo(200);
    assertThat(liveRead.getResponse().getContentAsByteArray())
        .isEqualTo("live-bytes".getBytes(StandardCharsets.UTF_8));
    assertThat(liveRead.getResponse().getContentType()).isEqualTo("image/png");
    assertThat(liveRead.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
        .contains("inline")
        .contains("live.png");
    assertThat(liveRead.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(liveRead.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
    assertThat(liveRead.getResponse().getHeader("Content-Security-Policy"))
        .isEqualTo("sandbox; default-src 'none'");

    // 正文里的 UUID 大小写不影响授权：保存与快照比对都不区分大小写。
    assertThat(attachment(projectHost, upper, null).getResponse().getStatus()).isEqualTo(200);

    MvcResult missing = attachment(projectHost, UUID.randomUUID().toString(), null);
    assertThat(missing.getResponse().getStatus()).isEqualTo(404);
    MvcResult internalRead = attachment(projectHost, inside, null);
    assertThat(internalRead.getResponse().getStatus()).isEqualTo(404);
    assertThat(internalRead.getResponse().getContentAsString())
        .isEqualTo(missing.getResponse().getContentAsString());
    assertThat(attachment(projectHost, draft, null).getResponse().getStatus()).isEqualTo(404);
    assertThat(attachment(projectHost, publicOp, null).getResponse().getStatus()).isEqualTo(200);
    assertThat(attachment(projectHost, internalOp, null).getResponse().getStatus()).isEqualTo(404);

    // 项目管理员（写权限）能读本组织全部附件，包括只有草稿引用的。
    MvcResult workspaceLive = workspaceAttachment(cookie, live);
    assertThat(workspaceLive.getResponse().getStatus()).isEqualTo(200);
    assertThat(workspaceLive.getResponse().getHeader(HttpHeaders.CACHE_CONTROL))
        .isEqualTo("no-store");
    assertThat(workspaceAttachment(cookie, draft).getResponse().getStatus()).isEqualTo(200);
    assertThat(workspaceAttachment(cookie, internalOp).getResponse().getStatus()).isEqualTo(200);

    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgIdOfCookie(cookie),
        UUID.fromString(project),
        userIdOfCookie(cookie));
    // 普通内部读者只读已发布快照引用，草稿引用仍然不存在。
    assertThat(workspaceAttachment(cookie, live).getResponse().getStatus()).isEqualTo(200);
    assertThat(workspaceAttachment(cookie, inside).getResponse().getStatus()).isEqualTo(200);
    assertThat(workspaceAttachment(cookie, publicOp).getResponse().getStatus()).isEqualTo(200);
    assertThat(workspaceAttachment(cookie, internalOp).getResponse().getStatus()).isEqualTo(200);
    assertThat(workspaceAttachment(cookie, draft).getResponse().getStatus()).isEqualTo(404);

    // 操作描述里的附件还要求所属分组仍有同一版本的快照。只留下操作快照不算发布。
    jdbc.update("delete from node_snapshot where node_id = ?", publicGroup);
    assertThat(workspaceAttachment(cookie, publicOp).getResponse().getStatus()).isEqualTo(404);
    assertThat(attachment(projectHost, publicOp, null).getResponse().getStatus()).isEqualTo(404);
    assertThat(workspaceAttachment(cookie, live).getResponse().getStatus()).isEqualTo(200);
    jdbc.update(
        """
        insert into project_membership (org_id, project_id, user_id, role)
        values (?, ?, ?, 'project_admin')
        """,
        orgIdOfCookie(cookie),
        UUID.fromString(project),
        userIdOfCookie(cookie));

    MvcResult anonymousWorkspace = attachment("localhost", live, null);
    assertThat(anonymousWorkspace.getResponse().getStatus()).isEqualTo(401);

    String otherCookie = register("Bob", "Org Other");
    String otherProject = createProject(otherCookie, "Other", host("oth"));
    String otherVersion = createVersion(otherCookie, otherProject, "v1");
    String otherHost = hostOf(otherCookie, otherProject);
    assertThat(workspaceAttachment(otherCookie, live).getResponse().getStatus()).isEqualTo(404);
    assertThat(attachment(otherHost, live, null).getResponse().getStatus()).isEqualTo(404);

    // 正文不能引用其他组织的附件；不存在的附件同样整次拒绝。
    assertThat(
            rawCreatePage(
                    otherCookie, otherProject, otherVersion, "Cross", "cross-ref", image(live))
                .getResponse()
                .getStatus())
        .isEqualTo(400);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from node_draft where project_id = ? and slug = 'cross-ref'",
                Integer.class,
                UUID.fromString(otherProject)))
        .isZero();
    String otherAttachment =
        upload(otherCookie, otherProject, "other.png", "image/png", bytes("x"));
    assertThat(
            rawUpdatePage(
                    cookie, project, version, livePage, "Live", "live", image(otherAttachment))
                .getResponse()
                .getStatus())
        .isEqualTo(400);
    assertThat(
            jdbc.queryForObject(
                "select body from node_draft where node_id = ?",
                String.class,
                UUID.fromString(livePage)))
        .isEqualTo(image(live));
    assertThat(
            rawCreatePage(
                    cookie, project, version, "Ghost", "ghost", image(UUID.randomUUID().toString()))
                .getResponse()
                .getStatus())
        .isEqualTo(400);
  }

  @Test
  void logoIsAnonymouslyReadableOnlyOnItsProjectHostAndForOrgReaders() throws Exception {
    String cookie = register("Cleo", "Org Logo");
    String project = createProject(cookie, "Logo", host("logo"));
    String logo = upload(cookie, project, "logo.png", "image/png", bytes("logo-bytes"));
    updatePortal(cookie, project, "Logo", logo, "#224466");

    String projectHost = hostOf(cookie, project);
    MvcResult read = attachment(projectHost, logo, null);
    assertThat(read.getResponse().getStatus()).isEqualTo(200);
    assertThat(read.getResponse().getContentAsByteArray())
        .isEqualTo("logo-bytes".getBytes(StandardCharsets.UTF_8));

    String otherCookie = register("Dana", "Org Other Logo");
    String otherProject = createProject(otherCookie, "Other Logo", host("othlogo"));
    assertThat(attachment(hostOf(otherCookie, otherProject), logo, null).getResponse().getStatus())
        .isEqualTo(404);

    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgIdOfCookie(cookie),
        UUID.fromString(project),
        userIdOfCookie(cookie));
    assertThat(workspaceAttachment(cookie, logo).getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  void uploadRequiresProjectWriterAndCleansUpTheObjectWhenMetadataFails() throws Exception {
    String cookie = register("Eli", "Org Upload");
    String project = createProject(cookie, "Upload", host("upl"));
    String attachmentId = upload(cookie, project, "one.png", "image/png", bytes("one"));
    UUID orgId = orgIdOfCookie(cookie);
    assertThat(
            jdbc.queryForObject(
                "select object_key from attachment where org_id = ? and id = ?",
                String.class,
                orgId,
                UUID.fromString(attachmentId)))
        .isEqualTo(orgId + "/" + attachmentId);

    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgId,
        UUID.fromString(project),
        userIdOfCookie(cookie));
    assertThat(
            rawUpload(cookie, project, "no.png", "image/png", bytes("no"))
                .getResponse()
                .getStatus())
        .isEqualTo(403);
    jdbc.update(
        """
        insert into project_membership (org_id, project_id, user_id, role)
        values (?, ?, ?, 'editor')
        """,
        orgId,
        UUID.fromString(project),
        userIdOfCookie(cookie));
    upload(cookie, project, "editor.png", "image/png", bytes("editor"));
    // 单文件上限本身可以传满；整请求上限要留出 multipart 开销。
    upload(cookie, project, "limit.bin", "application/octet-stream", new byte[4096]);
    assertThat(
            rawUpload(cookie, project, "big.bin", "application/octet-stream", new byte[5000])
                .getResponse()
                .getStatus())
        .isEqualTo(400);

    String otherCookie = register("Fay", "Org Upload Other");
    assertThat(
            rawUpload(otherCookie, project, "cross.png", "image/png", bytes("cross"))
                .getResponse()
                .getStatus())
        .isEqualTo(404);
    assertThat(
            rawUpload(
                    cookie,
                    project,
                    "portal.png",
                    "image/png",
                    bytes("portal"),
                    hostOf(cookie, project))
                .getResponse()
                .getStatus())
        .isEqualTo(404);

    String brokenCookie = register("Gus", "Org Broken");
    String brokenProject = createProject(brokenCookie, "Broken", host("brk"));
    UUID brokenOrg = orgIdOfCookie(brokenCookie);
    jdbc.execute(
        """
        create or replace function faircopy_fail_attachment() returns trigger
        language plpgsql as $$
        begin
          raise exception 'attachment failed';
        end $$
        """);
    jdbc.execute(
        """
        create trigger faircopy_fail_attachment
        before insert on attachment
        for each row execute function faircopy_fail_attachment()
        """);
    try {
      assertThat(
              rawUpload(brokenCookie, brokenProject, "boom.png", "image/png", bytes("boom"))
                  .getResponse()
                  .getStatus())
          .isEqualTo(500);
    } finally {
      jdbc.execute("drop trigger if exists faircopy_fail_attachment on attachment");
      jdbc.execute("drop function if exists faircopy_fail_attachment()");
    }
    assertThat(
            jdbc.queryForObject(
                "select count(*) from attachment where org_id = ?", Integer.class, brokenOrg))
        .isZero();
    try (S3Client s3 = s3()) {
      assertThat(
              s3.listObjectsV2(request -> request.bucket(S3_BUCKET).prefix(brokenOrg + "/"))
                  .contents())
          .isEmpty();
    }
  }

  @Test
  void portalSettingsRequireProjectAdminAndExposeTheLogo() throws Exception {
    String cookie = register("Hana", "Org Portal");
    String project = createProject(cookie, "Portal", host("prt"));
    String version = createVersion(cookie, project, "v1");
    createPage(cookie, project, version, "Home", "home", "portal-home");
    publish(cookie, project, version);
    setVisibility(cookie, project, version, pageNode(project, version, "home"), "public");
    setLatest(cookie, project, version);
    String logo = upload(cookie, project, "logo.png", "image/png", bytes("logo"));
    UUID projectId = UUID.fromString(project);
    UUID orgId = orgIdOfCookie(cookie);

    MvcResult updated = updatePortal(cookie, project, "New Portal", logo, "#A1B2C3");
    assertThat(updated.getResponse().getStatus()).isEqualTo(200);
    assertThat(projectPortal(projectId).get("display_name")).isEqualTo("New Portal");
    assertThat(projectPortal(projectId).get("primary_color")).isEqualTo("#a1b2c3");
    assertThat(projectPortal(projectId).get("logo_attachment_id")).isEqualTo(UUID.fromString(logo));
    assertThat(
            jdbc.queryForObject(
                "select host_label from project where id = ?", String.class, projectId))
        .isEqualTo(hostLabelOf(project));

    MvcResult portal =
        mvc.perform(get("/api/portal").header("Host", hostOf(cookie, project)))
            .andExpect(status().isOk())
            .andReturn();
    Map<String, Object> document = jsonMap(portal.getResponse().getContentAsString());
    assertThat(document.get("displayName")).isEqualTo("New Portal");
    assertThat(document.get("primaryColor")).isEqualTo("#a1b2c3");
    assertThat(document.get("logoUrl")).isEqualTo("/api/attachments/" + logo);

    jdbc.update(
        "update project_membership set role = 'editor' where org_id = ? and project_id = ? and user_id = ?",
        orgId,
        projectId,
        userIdOfCookie(cookie));
    assertThat(updatePortal(cookie, project, "Editor", logo, "#a1b2c3").getResponse().getStatus())
        .isEqualTo(403);
    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgId,
        projectId,
        userIdOfCookie(cookie));
    assertThat(updatePortal(cookie, project, "Reader", logo, "#a1b2c3").getResponse().getStatus())
        .isEqualTo(403);
    jdbc.update(
        """
        insert into project_membership (org_id, project_id, user_id, role)
        values (?, ?, ?, 'project_admin')
        """,
        orgId,
        projectId,
        userIdOfCookie(cookie));

    assertThat(updatePortal(cookie, project, "Bad Color", logo, "red").getResponse().getStatus())
        .isEqualTo(400);
    assertThat(updatePortal(cookie, project, "  ", logo, "#a1b2c3").getResponse().getStatus())
        .isEqualTo(400);
    MvcResult tooLong = updatePortal(cookie, project, "x".repeat(81), logo, "#a1b2c3");
    assertThat(tooLong.getResponse().getStatus()).isEqualTo(400);
    assertThat(jsonMap(tooLong.getResponse().getContentAsString()).get("message"))
        .isEqualTo("项目名称最长 80 个字符");

    String otherCookie = register("Iris", "Org Portal Other");
    String otherProject = createProject(otherCookie, "Other Portal", host("prtoth"));
    String otherLogo = upload(otherCookie, otherProject, "other.png", "image/png", bytes("other"));
    assertThat(
            updatePortal(cookie, project, "Cross Logo", otherLogo, "#a1b2c3")
                .getResponse()
                .getStatus())
        .isEqualTo(400);
    assertThat(projectPortal(projectId).get("display_name")).isEqualTo("New Portal");
  }

  @Test
  void linksResolveOnlyPublishedPublicTargetsAndLeakNothing() throws Exception {
    String cookie = register("Jo", "Org Links");
    String project = createProject(cookie, "Links", host("lnk"));
    String version = createVersion(cookie, project, "v1");
    createPage(cookie, project, version, "Target", "target", "target-body");
    createPage(cookie, project, version, "Secret Title", "secret", "secret-body");
    String specId = json(importSpec(cookie, project, version, LINK_SPEC), "specId");

    String v2 = createVersion(cookie, project, "v2");
    createPage(cookie, project, v2, "Only V2 Title", "only-v2", "only-v2-body");
    String v2Spec = json(importSpec(cookie, project, v2, LINK_SPEC), "specId");

    String otherCookie = register("Kai", "Org Links Other");
    String otherProject = createProject(otherCookie, "Other Links", host("lnkoth"));
    String otherVersion = createVersion(otherCookie, otherProject, "v1");
    createPage(otherCookie, otherProject, otherVersion, "Only B Title", "only-b", "only-b-body");
    String otherSpec =
        json(importSpec(otherCookie, otherProject, otherVersion, LINK_SPEC), "specId");

    String startBody =
        """
        [公开](target)

        [内部](secret)

        [草稿](draft-only)

        [缺失](missing-target)

        [外部](https://example.com/doc)

        [操作](operation:%s/GET/pets)

        [内部操作](operation:%s/GET/hidden)

        [跨版本](operation:%s/GET/pets)

        [跨项目](operation:%s/GET/pets)
        """
            .formatted(specId, specId, v2Spec, otherSpec);
    createPage(cookie, project, version, "Start", "start", startBody);
    publish(cookie, project, version);
    setVisibility(cookie, project, version, pageNode(project, version, "start"), "public");
    setVisibility(cookie, project, version, pageNode(project, version, "target"), "public");
    setVisibility(cookie, project, version, groupNode(specId, "pets"), "public");
    setVisibility(cookie, project, version, groupNode(specId, "hidden"), "internal");
    setLatest(cookie, project, version);
    createPage(cookie, project, version, "Draft Only Title", "draft-only", "draft-only-body");

    MvcResult portal =
        mvc.perform(get("/api/portal/pages/start").header("Host", hostOf(cookie, project)))
            .andExpect(status().isOk())
            .andReturn();
    String portalBody = portal.getResponse().getContentAsString();
    Map<String, Object> portalJson = jsonMap(portalBody);
    Map<String, Object> pages = nested(portalJson, "linkTargets", "pages");
    Map<String, Object> operations = nested(portalJson, "linkTargets", "operations");
    assertThat(pages).containsEntry("target", "/v/v1/target");
    assertThat(pages).containsEntry("start", "/v/v1/start");
    assertThat(pages)
        .doesNotContainKeys("secret", "draft-only", "missing-target", "only-v2", "only-b");
    assertThat(operations).containsKey(specId + "/GET/pets");
    assertThat(operations)
        .doesNotContainKeys(specId + "/GET/hidden", v2Spec + "/GET/pets", otherSpec + "/GET/pets");
    assertThat(operations.get(specId + "/GET/pets"))
        .isEqualTo("/v/v1/pets#operation-get-pets-0f8d008c");
    assertThat(portalBody)
        .doesNotContain("Secret Title")
        .doesNotContain("secret-body")
        .doesNotContain("Hidden op")
        .doesNotContain("Draft Only Title")
        .doesNotContain("draft-only-body")
        .doesNotContain("Only V2 Title")
        .doesNotContain("Only B Title");

    MvcResult group =
        mvc.perform(get("/api/portal/pages/pets").header("Host", hostOf(cookie, project)))
            .andExpect(status().isOk())
            .andReturn();
    Map<String, Object> groupJson = jsonMap(group.getResponse().getContentAsString());
    @SuppressWarnings("unchecked")
    Map<String, Object> groupView = (Map<String, Object>) groupJson.get("group");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> groupOperations =
        (List<Map<String, Object>>) groupView.get("operations");
    assertThat(groupOperations).hasSize(1);
    assertThat(groupOperations.get(0).get("anchor")).isEqualTo("operation-get-pets-0f8d008c");
    assertThat(
            mvc.perform(get("/api/portal/pages/hidden").header("Host", hostOf(cookie, project)))
                .andReturn()
                .getResponse()
                .getStatus())
        .isEqualTo(404);

    Map<String, Object> editorTargets = workspaceTargets(cookie, project, version);
    Map<String, Object> editorPages = nested(editorTargets, "pages");
    Map<String, Object> editorOperations = nested(editorTargets, "operations");
    assertThat(editorPages).containsKeys("start", "target", "secret", "draft-only");
    assertThat(editorPages).doesNotContainKeys("only-v2", "only-b");
    assertThat(editorOperations)
        .containsKeys(specId + "/GET/pets", specId + "/GET/hidden")
        .doesNotContainKeys(v2Spec + "/GET/pets", otherSpec + "/GET/pets");

    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgIdOfCookie(cookie),
        UUID.fromString(project),
        userIdOfCookie(cookie));
    Map<String, Object> readerTargets = workspaceTargets(cookie, project, version);
    Map<String, Object> readerPages = nested(readerTargets, "pages");
    Map<String, Object> readerOperations = nested(readerTargets, "operations");
    assertThat(readerPages).containsKeys("start", "target", "secret");
    assertThat(readerPages).doesNotContainKeys("draft-only", "only-v2", "only-b");
    assertThat(readerOperations)
        .containsKeys(specId + "/GET/pets", specId + "/GET/hidden")
        .doesNotContainKeys(v2Spec + "/GET/pets", otherSpec + "/GET/pets");
    assertThat(JSON.writeValueAsString(readerTargets)).doesNotContain("Draft Only Title");
  }

  @Test
  void operationAnchorsStayDistinctAndMatchThePortalGroupIds() throws Exception {
    String cookie = register("Mia", "Org Anchors");
    String project = createProject(cookie, "Anchors", host("anc"));
    String version = createVersion(cookie, project, "v1");
    String specId = json(importSpec(cookie, project, version, ANCHOR_SPEC), "specId");
    publish(cookie, project, version);
    setVisibility(cookie, project, version, groupNode(specId, "users"), "public");
    setLatest(cookie, project, version);

    MvcResult portal =
        mvc.perform(get("/api/portal/pages/users").header("Host", hostOf(cookie, project)))
            .andExpect(status().isOk())
            .andReturn();
    Map<String, Object> document = jsonMap(portal.getResponse().getContentAsString());
    Map<String, Object> groupView = nested(document, "group");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> operations = (List<Map<String, Object>>) groupView.get("operations");
    assertThat(operations).hasSize(2);
    String byId = anchorOf(operations, "/users/{id}");
    String literal = anchorOf(operations, "/users/id");
    assertThat(byId).isNotEqualTo(literal);

    Map<String, Object> targets = nested(document, "linkTargets", "operations");
    assertThat(targets).containsEntry(specId + "/GET/users/{id}", "/v/v1/users#" + byId);
    assertThat(targets).containsEntry(specId + "/GET/users/id", "/v/v1/users#" + literal);
  }

  @Test
  void importRejectsOperationDescriptionsThatReferenceForeignAttachments() throws Exception {
    String cookie = register("Nia", "Org Import Att");
    String project = createProject(cookie, "Import Att", host("impa"));
    String version = createVersion(cookie, project, "v1");
    String own = upload(cookie, project, "own.png", "image/png", bytes("own"));

    String otherCookie = register("Oli", "Org Import Other");
    String otherProject = createProject(otherCookie, "Other Import", host("impoth"));
    String foreign =
        upload(otherCookie, otherProject, "foreign.png", "image/png", bytes("foreign"));
    UUID projectId = UUID.fromString(project);

    assertThat(
            rawImportSpec(cookie, project, version, descriptionSpec(foreign, foreign))
                .getResponse()
                .getStatus())
        .isEqualTo(400);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from spec where project_id = ?", Integer.class, projectId))
        .isZero();

    assertThat(
            rawImportSpec(
                    cookie, project, version, descriptionSpec(UUID.randomUUID().toString(), own))
                .getResponse()
                .getStatus())
        .isEqualTo(400);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from spec where project_id = ?", Integer.class, projectId))
        .isZero();

    // 合法导入：描述里的 UUID 即使大写，发布后的门户读取也必须能命中同一个附件。
    String upper = own.toUpperCase(Locale.ROOT);
    String specId =
        json(importSpec(cookie, project, version, descriptionSpec(upper, upper)), "specId");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from spec where project_id = ?", Integer.class, projectId))
        .isEqualTo(1);
    publish(cookie, project, version);
    setVisibility(cookie, project, version, groupNode(specId, "pets"), "public");
    assertThat(attachment(hostOf(cookie, project), own, null).getResponse().getStatus())
        .isEqualTo(200);
  }

  @Test
  void attachmentHeadersAreSafeForHostileFilenamesAndTypes() throws Exception {
    String cookie = register("Lena", "Org Headers");
    String project = createProject(cookie, "Headers", host("hdr"));
    String attachmentId =
        upload(
            cookie,
            project,
            "报告\r\nX-Evil: 1.png",
            "text/html; charset=utf-8",
            bytes("header-bytes"));

    MvcResult read = workspaceAttachment(cookie, attachmentId);
    assertThat(read.getResponse().getStatus()).isEqualTo(200);
    assertThat(read.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_OCTET_STREAM_VALUE);
    String disposition = read.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION);
    assertThat(disposition).contains("inline").contains("filename*=");
    assertThat(disposition).doesNotContain("\r").doesNotContain("\n");
    assertThat(read.getResponse().getHeader("X-Evil")).isNull();
    assertThat(read.getResponse().getContentAsByteArray())
        .isEqualTo("header-bytes".getBytes(StandardCharsets.UTF_8));
  }

  private String register(String name, String org) throws Exception {
    String email = "user-" + UUID.randomUUID() + "@example.com";
    MvcResult result =
        mvc.perform(
                post("/api/register")
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json(
                            Map.of(
                                "email",
                                email,
                                "password",
                                "password-1",
                                "displayName",
                                name,
                                "organizationName",
                                org))))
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
                    .content(json(Map.of("name", name, "hostLabel", host))))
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
                    .content(json(Map.of("label", label))))
            .andExpect(status().isOk())
            .andReturn();
    return json(result, "id");
  }

  private String createPage(
      String cookie, String project, String version, String title, String slug, String body)
      throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/projects/" + project + "/versions/" + version + "/pages")
                    .cookie(session(cookie))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json(Map.of("title", title, "slug", slug, "body", body))))
            .andExpect(status().isOk())
            .andReturn();
    return json(result, "nodeId");
  }

  private MvcResult rawCreatePage(
      String cookie, String project, String version, String title, String slug, String body)
      throws Exception {
    return mvc.perform(
            post("/api/projects/" + project + "/versions/" + version + "/pages")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("title", title, "slug", slug, "body", body))))
        .andReturn();
  }

  private MvcResult rawUpdatePage(
      String cookie,
      String project,
      String version,
      String nodeId,
      String title,
      String slug,
      String body)
      throws Exception {
    return mvc.perform(
            put("/api/projects/" + project + "/versions/" + version + "/pages/" + nodeId)
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("title", title, "slug", slug, "body", body))))
        .andReturn();
  }

  private MvcResult importSpec(String cookie, String project, String version, String document)
      throws Exception {
    MvcResult result = rawImportSpec(cookie, project, version, document);
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    return result;
  }

  private MvcResult rawImportSpec(String cookie, String project, String version, String document)
      throws Exception {
    return mvc.perform(
            post("/api/projects/" + project + "/versions/" + version + "/specs")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("document", document))))
        .andReturn();
  }

  private void publish(String cookie, String project, String version) throws Exception {
    mvc.perform(
            post("/api/projects/" + project + "/versions/" + version + "/publish")
                .cookie(session(cookie))
                .header("Host", "localhost"))
        .andExpect(status().isNoContent());
  }

  private void setVisibility(
      String cookie, String project, String version, UUID nodeId, String visibility)
      throws Exception {
    mvc.perform(
            put("/api/projects/"
                    + project
                    + "/versions/"
                    + version
                    + "/pages/"
                    + nodeId
                    + "/visibility")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("visibility", visibility))))
        .andExpect(status().isNoContent());
  }

  private void setLatest(String cookie, String project, String version) throws Exception {
    mvc.perform(
            post("/api/projects/" + project + "/latest")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("versionId", version))))
        .andExpect(status().isNoContent());
  }

  private MvcResult updatePortal(
      String cookie, String project, String displayName, String logoAttachmentId, String color)
      throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("displayName", displayName);
    body.put("logoAttachmentId", logoAttachmentId);
    body.put("primaryColor", color);
    return mvc.perform(
            put("/api/projects/" + project + "/portal")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(body)))
        .andReturn();
  }

  private String upload(
      String cookie, String project, String filename, String contentType, byte[] content)
      throws Exception {
    MvcResult result = rawUpload(cookie, project, filename, contentType, content);
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    return json(result, "id");
  }

  private MvcResult rawUpload(
      String cookie, String project, String filename, String contentType, byte[] content)
      throws Exception {
    return rawUpload(cookie, project, filename, contentType, content, "localhost");
  }

  private MvcResult rawUpload(
      String cookie,
      String project,
      String filename,
      String contentType,
      byte[] content,
      String host)
      throws Exception {
    MockMultipartFile file = new MockMultipartFile("file", filename, contentType, content);
    return mvc.perform(
            multipart("/api/attachments")
                .file(file)
                .param("projectId", project)
                .cookie(session(cookie))
                .header("Host", host))
        .andReturn();
  }

  private MvcResult attachment(String host, String attachmentId, String cookie) throws Exception {
    var request = get("/api/attachments/" + attachmentId).header("Host", host);
    if (cookie != null) {
      request.cookie(session(cookie));
    }
    return mvc.perform(request).andReturn();
  }

  private MvcResult workspaceAttachment(String cookie, String attachmentId) throws Exception {
    return attachment("localhost", attachmentId, cookie);
  }

  private Map<String, Object> workspaceTargets(String cookie, String project, String version)
      throws Exception {
    MvcResult result =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/link-targets")
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn();
    return jsonMap(result.getResponse().getContentAsString());
  }

  private static String anchorOf(List<Map<String, Object>> operations, String path) {
    return operations.stream()
        .filter(operation -> path.equals(operation.get("path")))
        .map(operation -> String.valueOf(operation.get("anchor")))
        .findFirst()
        .orElseThrow();
  }

  private UUID groupNode(String specId, String tag) {
    return jdbc.queryForObject(
        "select id from node where spec_id = ? and kind = 'api_group' and api_tag = ?",
        UUID.class,
        UUID.fromString(specId),
        tag);
  }

  private UUID pageNode(String project, String version, String slug) {
    return jdbc.queryForObject(
        "select node_id from node_draft where project_id = ? and version_id = ? and slug = ?",
        UUID.class,
        UUID.fromString(project),
        UUID.fromString(version),
        slug);
  }

  private String hostOf(String cookie, String project) {
    return hostLabelOf(project) + ".localhost";
  }

  private String hostLabelOf(String project) {
    return jdbc.queryForObject(
        "select host_label from project where id = ?", String.class, UUID.fromString(project));
  }

  private Map<String, Object> projectPortal(UUID projectId) {
    return jdbc.queryForMap("select * from project_portal where project_id = ?", projectId);
  }

  private UUID orgIdOfCookie(String sessionId) {
    return jdbc.queryForObject(
        "select org_id from session where id = ?", UUID.class, UUID.fromString(sessionId));
  }

  private UUID userIdOfCookie(String sessionId) {
    return jdbc.queryForObject(
        "select user_id from session where id = ?", UUID.class, UUID.fromString(sessionId));
  }

  private static String descriptionSpec(String publicAttachment, String internalAttachment) {
    return """
        openapi: 3.0.3
        info:
          title: Attachments
          version: 1.0.0
        paths:
          /pets:
            get:
              operationId: listPets
              summary: List pets
              description: "public %s"
              tags: [pets]
              responses:
                "200":
                  description: ok
          /hidden:
            get:
              operationId: hiddenPets
              summary: Hidden op
              description: "internal %s"
              tags: [hidden]
              responses:
                "200":
                  description: ok
        """
        .formatted(attachmentUrl(publicAttachment), attachmentUrl(internalAttachment));
  }

  private static String attachmentUrl(String attachmentId) {
    return "/api/attachments/" + attachmentId;
  }

  private static String image(String attachmentId) {
    return "![x](" + attachmentUrl(attachmentId) + ")";
  }

  private static byte[] bytes(String value) {
    return value.getBytes(StandardCharsets.UTF_8);
  }

  private static String host(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  private static Cookie session(String id) {
    return new Cookie("fc_session", id);
  }

  private static String json(Object value) throws Exception {
    return JSON.writeValueAsString(value);
  }

  private static String json(MvcResult result, String field) throws Exception {
    Map<String, Object> body = jsonMap(result.getResponse().getContentAsString());
    Object value = body.get(field);
    assertThat(value).isNotNull();
    return String.valueOf(value);
  }

  private static Map<String, Object> jsonMap(String body) throws Exception {
    return JSON.readValue(body, Map.class);
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> nested(Map<String, Object> root, String... path) {
    Object current = root;
    for (String key : path) {
      current = ((Map<String, Object>) current).get(key);
    }
    return (Map<String, Object>) current;
  }

  private static String s3Endpoint() {
    return "http://" + minio.getHost() + ":" + minio.getMappedPort(9000);
  }

  private static S3Client s3() {
    return S3Client.builder()
        .endpointOverride(URI.create(s3Endpoint()))
        .region(Region.US_EAST_1)
        .credentialsProvider(
            StaticCredentialsProvider.create(AwsBasicCredentials.create(S3_USER, S3_SECRET)))
        .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
        .httpClientBuilder(Apache5HttpClient.builder())
        .build();
  }
}
