package faircopy.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.time.OffsetDateTime;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("api")
@Testcontainers
class DraftAndPortalTest {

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

  @Test
  void registerCreatesOwnerAndDoesNotStoreThePassword() throws Exception {
    String email = email();
    MvcResult result =
        mvc.perform(
                post("/api/register")
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"email":"%s","password":"password-1","displayName":"Ada","organizationName":"Ada Org"}
                        """
                            .formatted(email)))
            .andExpect(status().isOk())
            .andReturn();
    String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
    assertThat(setCookie).contains("fc_session=");
    assertThat(setCookie).contains("HttpOnly");
    assertThat(setCookie).contains("SameSite=Lax");
    assertThat(setCookie).contains("Secure");
    assertThat(setCookie.toLowerCase()).doesNotContain("domain=");
    assertThat(result.getResponse().getContentAsString()).contains("Ada Org").contains("owner");

    String hash =
        jdbc.queryForObject(
            "select password_hash from app_user where email = ?", String.class, email);
    assertThat(hash).isNotEqualTo("password-1").startsWith("$2");
    String role =
        jdbc.queryForObject(
            """
            select m.role from org_membership m
            join app_user u on u.id = m.user_id
            where u.email = ?
            """,
            String.class,
            email);
    assertThat(role).isEqualTo("owner");
    UUID orgId = orgId(email);
    Integer sessions =
        jdbc.queryForObject(
            "select count(*) from session where org_id = ? and expires_at > now()",
            Integer.class,
            orgId);
    assertThat(sessions).isEqualTo(1);
  }

  @Test
  void creatingAProjectWritesPortalConfigAndRollsBackTogether() throws Exception {
    String cookie = register("North", "North Org");
    MvcResult created =
        mvc.perform(
                post("/api/projects")
                    .cookie(session(cookie))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"Northwind\",\"hostLabel\":\"northwind\"}"))
            .andExpect(status().isOk())
            .andReturn();
    String projectId = json(created, "id");
    UUID orgId = orgIdOfCookie(cookie);
    var portal =
        jdbc.queryForMap(
            """
            select display_name, logo_attachment_id, primary_color
            from project_portal where project_id = ? and org_id = ?
            """,
            UUID.fromString(projectId),
            orgId);
    assertThat(portal.get("display_name")).isEqualTo("Northwind");
    assertThat(portal.get("logo_attachment_id")).isNull();
    assertThat(portal.get("primary_color")).isNull();
    String membership =
        jdbc.queryForObject(
            """
            select role from project_membership
            where org_id = ? and project_id = ?
            """,
            String.class,
            orgId,
            UUID.fromString(projectId));
    assertThat(membership).isEqualTo("project_admin");

    jdbc.execute(
        """
        create or replace function faircopy_fail_portal() returns trigger
        language plpgsql as $$
        begin
          raise exception 'portal failed';
        end $$
        """);
    jdbc.execute(
        """
        create trigger faircopy_fail_portal
        before insert on project_portal
        for each row execute function faircopy_fail_portal()
        """);
    try {
      mvc.perform(
              post("/api/projects")
                  .cookie(session(cookie))
                  .header("Host", "localhost")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"name\":\"Broken\",\"hostLabel\":\"broken-host\"}"))
          .andExpect(status().isInternalServerError());
      Integer projects =
          jdbc.queryForObject(
              "select count(*) from project where host_label = 'broken-host'", Integer.class);
      Integer portals =
          jdbc.queryForObject(
              "select count(*) from project_portal where display_name = 'Broken'", Integer.class);
      assertThat(projects).isZero();
      assertThat(portals).isZero();
    } finally {
      jdbc.execute("drop trigger if exists faircopy_fail_portal on project_portal");
      jdbc.execute("drop function if exists faircopy_fail_portal()");
    }
  }

  @Test
  void organizationACannotReadOrganizationB() throws Exception {
    String cookieA = register("Ann", "Org A");
    String projectA = createProject(cookieA, "Alpha", "alpha-docs");
    String versionA = createVersion(cookieA, projectA, "v1");
    String pageA = createPage(cookieA, projectA, versionA, "Secret", "secret", "secret-from-a");
    publish(cookieA, projectA, versionA);
    setVisibility(cookieA, projectA, versionA, pageA, "public");
    setLatest(cookieA, projectA, versionA);
    String cookieB = register("Bea", "Org B");

    MvcResult denied =
        mvc.perform(
                get("/api/projects/" + projectA)
                    .cookie(session(cookieB))
                    .header("Host", "localhost"))
            .andExpect(status().isNotFound())
            .andReturn();
    MvcResult preview =
        mvc.perform(
                get("/api/projects/" + projectA + "/versions/" + versionA + "/pages/" + pageA)
                    .cookie(session(cookieB))
                    .header("Host", "localhost"))
            .andExpect(status().isNotFound())
            .andReturn();
    assertThat(denied.getResponse().getContentAsString())
        .isEqualTo(preview.getResponse().getContentAsString())
        .doesNotContain("secret-from-a")
        .doesNotContain("Alpha");
    String list =
        mvc.perform(get("/api/projects").cookie(session(cookieB)).header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(list).doesNotContain("secret-from-a").doesNotContain("alpha-docs");
  }

  @Test
  void portalNotFoundDoesNotDistinguishUnpublishedInternalOrUnknownHost() throws Exception {
    String cookie = register("Cara", "Org C");
    String project = createProject(cookie, "Portal Co", "portal-co");
    String version = createVersion(cookie, project, "v1");
    String page = createPage(cookie, project, version, "Hidden", "hidden", "unpublished-body");

    MvcResult unpublished = portal("/api/portal/pages/hidden", "portal-co.localhost", cookie);
    publish(cookie, project, version);
    setLatest(cookie, project, version);
    MvcResult internalPage = portal("/api/portal/pages/hidden", "portal-co.localhost", cookie);
    MvcResult internalHome = portal("/api/portal", "portal-co.localhost", cookie);
    MvcResult unknownLabel = portal("/api/portal", "missing.localhost", cookie);
    MvcResult unknownParent = portal("/api/portal", "docs.example", cookie);
    MvcResult platform = portal("/api/portal", "localhost", cookie);

    String body = unpublished.getResponse().getContentAsString();
    assertThat(unpublished.getResponse().getStatus()).isEqualTo(404);
    assertThat(internalPage.getResponse().getStatus()).isEqualTo(404);
    assertThat(internalHome.getResponse().getStatus()).isEqualTo(404);
    assertThat(unknownLabel.getResponse().getStatus()).isEqualTo(404);
    assertThat(unknownParent.getResponse().getStatus()).isEqualTo(404);
    assertThat(platform.getResponse().getStatus()).isEqualTo(404);
    assertThat(internalPage.getResponse().getContentAsString()).isEqualTo(body);
    assertThat(internalHome.getResponse().getContentAsString()).isEqualTo(body);
    assertThat(unknownLabel.getResponse().getContentAsString()).isEqualTo(body);
    assertThat(unknownParent.getResponse().getContentAsString()).isEqualTo(body);
    assertThat(platform.getResponse().getContentAsString()).isEqualTo(body);
    assertThat(body)
        .doesNotContain("unpublished")
        .doesNotContain("internal")
        .doesNotContain("Portal Co");
    assertThat(body).doesNotContain("unpublished-body").doesNotContain("hidden");

    setVisibility(cookie, project, version, page, "public");
    updatePage(cookie, project, version, page, "Hidden", "hidden", "draft-after-publish");
    MvcResult published =
        mvc.perform(
                get("/api/portal/pages/hidden")
                    .header("Host", "portal-co.localhost")
                    .cookie(session(cookie)))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(published.getResponse().getContentAsString())
        .contains("unpublished-body")
        .contains("Portal Co")
        .doesNotContain("draft-after-publish");
  }

  @Test
  void internalReaderCannotPreviewDraftsButEditorsCan() throws Exception {
    String cookie = register("Drew", "Org D");
    String project = createProject(cookie, "Drafts", "drafts-co");
    String version = createVersion(cookie, project, "v1");
    String page = createPage(cookie, project, version, "Notes", "notes", "draft-only-secret");
    UUID orgId = orgIdOfCookie(cookie);
    UUID userId = userId(cookie);

    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgId,
        UUID.fromString(project),
        userId);
    MvcResult readerPreview =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/pages/" + page)
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isNotFound())
            .andReturn();
    String readerVersion =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version)
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(readerPreview.getResponse().getContentAsString())
        .doesNotContain("draft-only-secret");
    assertThat(readerVersion)
        .contains("\"access\":\"published\"")
        .doesNotContain("draft-only-secret");

    jdbc.update(
        """
        insert into project_membership (org_id, project_id, user_id, role)
        values (?, ?, ?, 'editor')
        """,
        orgId,
        UUID.fromString(project),
        userId);
    String editorPreview =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/pages/" + page)
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(editorPreview).contains("draft-only-secret");
    mvc.perform(
            put("/api/projects/"
                    + project
                    + "/versions/"
                    + version
                    + "/pages/"
                    + page
                    + "/visibility")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"public\"}"))
        .andExpect(status().isForbidden());
    publish(cookie, project, version);
    updatePage(cookie, project, version, page, "Notes", "notes", "newer-draft-secret");

    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgId,
        UUID.fromString(project),
        userId);
    String publishedView =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version)
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(publishedView)
        .contains("draft-only-secret")
        .contains("\"access\":\"published\"")
        .doesNotContain("newer-draft-secret");
  }

  @Test
  void publishingV2DoesNotChangeV1OrLatest() throws Exception {
    String cookie = register("Eve", "Org E");
    String project = createProject(cookie, "Versions", "versions-co");
    String v1 = createVersion(cookie, project, "v1");
    String page = createPage(cookie, project, v1, "One", "one", "v1-body");
    publish(cookie, project, v1);
    setVisibility(cookie, project, v1, page, "public");
    setLatest(cookie, project, v1);
    String publishedAt =
        jdbc.queryForObject(
            "select published_at::text from product_version where id = ?",
            String.class,
            UUID.fromString(v1));
    String v2 = createVersion(cookie, project, "v2");
    String page2 = createPage(cookie, project, v2, "Two", "two", "v2-body");

    installV1Guards(UUID.fromString(v1), UUID.fromString(project));
    try {
      publish(cookie, project, v2);
    } finally {
      dropV1Guards();
    }

    assertThat(
            jdbc.queryForObject(
                "select body from node_snapshot where version_id = ?",
                String.class,
                UUID.fromString(v1)))
        .isEqualTo("v1-body");
    assertThat(
            jdbc.queryForObject(
                "select published_at::text from product_version where id = ?",
                String.class,
                UUID.fromString(v1)))
        .isEqualTo(publishedAt);
    assertThat(
            jdbc.queryForObject(
                "select latest_version_id from project where id = ?",
                UUID.class,
                UUID.fromString(project)))
        .isEqualTo(UUID.fromString(v1));
    assertThat(
            jdbc.queryForObject(
                "select visibility from node where id = ?", String.class, UUID.fromString(page)))
        .isEqualTo("public");
    setVisibility(cookie, project, v2, page2, "public");

    String home =
        mvc.perform(get("/api/portal").header("Host", "versions-co.localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(home).contains("v1-body").doesNotContain("v2-body");
    String second =
        mvc.perform(get("/api/portal?version=v2").header("Host", "versions-co.localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(second).contains("v2-body").doesNotContain("v1-body");

    String v3 = createVersion(cookie, project, "v3");
    mvc.perform(
            post("/api/projects/" + project + "/latest")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"versionId\":\"" + v3 + "\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void versionStateExposesPublishedAtOnlyAfterPublishing() throws Exception {
    String cookie = register("Gus", "Org G");
    String project = createProject(cookie, "Published", "published-co");
    MvcResult created =
        mvc.perform(
                post("/api/projects/" + project + "/versions")
                    .cookie(session(cookie))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"label\":\"v1\"}"))
            .andExpect(status().isOk())
            .andReturn();
    JsonNode createdVersion = JSON.readTree(created.getResponse().getContentAsString());
    String version = createdVersion.path("id").asString();
    assertThat(createdVersion.path("published").asBoolean()).isFalse();
    assertThat(createdVersion.has("publishedAt")).isTrue();
    assertThat(createdVersion.get("publishedAt").isNull()).isTrue();

    JsonNode before = projectDetail(cookie, project).path("versions").get(0);
    assertThat(before.path("id").asString()).isEqualTo(version);
    assertThat(before.path("published").asBoolean()).isFalse();
    assertThat(before.get("publishedAt").isNull()).isTrue();

    publish(cookie, project, version);
    JsonNode after = projectDetail(cookie, project).path("versions").get(0);
    assertThat(after.path("published").asBoolean()).isTrue();
    String publishedAt = after.path("publishedAt").asString();
    assertThat(publishedAt).isNotBlank();
    OffsetDateTime stored =
        jdbc.queryForObject(
            "select published_at from product_version where id = ?",
            OffsetDateTime.class,
            UUID.fromString(version));
    assertThat(OffsetDateTime.parse(publishedAt).toInstant()).isEqualTo(stored.toInstant());
  }

  @Test
  void publishRollsBackWhenASnapshotInsertFails() throws Exception {
    String cookie = register("Fay", "Org F");
    String project = createProject(cookie, "Rollback", "rollback-co");
    String version = createVersion(cookie, project, "v1");
    createPage(cookie, project, version, "Kept", "kept", "kept-body");
    publish(cookie, project, version);
    createPage(cookie, project, version, "boom", "boom", "boom-body");
    jdbc.execute(
        """
        create or replace function faircopy_fail_boom() returns trigger
        language plpgsql as $$
        begin
          if new.title = 'boom' then
            raise exception 'boom';
          end if;
          return new;
        end $$
        """);
    jdbc.execute(
        """
        create trigger faircopy_fail_boom
        before insert on node_snapshot
        for each row execute function faircopy_fail_boom()
        """);
    try {
      mvc.perform(
              post("/api/projects/" + project + "/versions/" + version + "/publish")
                  .cookie(session(cookie))
                  .header("Host", "localhost"))
          .andExpect(status().isInternalServerError());
    } finally {
      jdbc.execute("drop trigger if exists faircopy_fail_boom on node_snapshot");
      jdbc.execute("drop function if exists faircopy_fail_boom()");
    }
    assertThat(
            jdbc.queryForObject(
                """
                select body from node_snapshot
                where version_id = ? and slug = 'kept'
                """,
                String.class,
                UUID.fromString(version)))
        .isEqualTo("kept-body");
    Integer boomSnapshots =
        jdbc.queryForObject(
            "select count(*) from node_snapshot where version_id = ? and slug = 'boom'",
            Integer.class,
            UUID.fromString(version));
    assertThat(boomSnapshots).isZero();
    Integer boomDrafts =
        jdbc.queryForObject(
            "select count(*) from node_draft where version_id = ? and slug = 'boom'",
            Integer.class,
            UUID.fromString(version));
    assertThat(boomDrafts).isEqualTo(1);
  }

  @Test
  void projectAdminCanUnpublishWithoutDeletingTheDraft() throws Exception {
    String cookie = register("Gus", "Org G");
    String project = createProject(cookie, "Line", "line-co");
    String version = createVersion(cookie, project, "v1");
    String page = createPage(cookie, project, version, "Live", "live", "live-body");
    publish(cookie, project, version);
    setVisibility(cookie, project, version, page, "public");
    setLatest(cookie, project, version);
    mvc.perform(get("/api/portal/pages/live").header("Host", "line-co.localhost"))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/projects/"
                    + project
                    + "/versions/"
                    + version
                    + "/pages/"
                    + page
                    + "/unpublish")
                .cookie(session(cookie))
                .header("Host", "localhost"))
        .andExpect(status().isNoContent());
    MvcResult gone = portal("/api/portal/pages/live", "line-co.localhost", null);
    assertThat(gone.getResponse().getStatus()).isEqualTo(404);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from node_snapshot where node_id = ?",
                Integer.class,
                UUID.fromString(page)))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "select body from node_draft where node_id = ?",
                String.class,
                UUID.fromString(page)))
        .isEqualTo("live-body");
  }

  private JsonNode projectDetail(String cookie, String project) throws Exception {
    return JSON.readTree(
        mvc.perform(
                get("/api/projects/" + project).cookie(session(cookie)).header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString());
  }

  private MvcResult portal(String path, String host, String cookie) throws Exception {
    var request = get(path).header("Host", host);
    if (cookie != null) {
      request.cookie(session(cookie));
    }
    return mvc.perform(request).andReturn();
  }

  private String register(String name, String org) throws Exception {
    String email = email();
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

  private String createPage(
      String cookie, String project, String version, String title, String slug, String body)
      throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/projects/" + project + "/versions/" + version + "/pages")
                    .cookie(session(cookie))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"title\":\""
                            + title
                            + "\",\"slug\":\""
                            + slug
                            + "\",\"body\":\""
                            + body
                            + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    return json(result, "nodeId");
  }

  private void updatePage(
      String cookie,
      String project,
      String version,
      String page,
      String title,
      String slug,
      String body)
      throws Exception {
    mvc.perform(
            put("/api/projects/" + project + "/versions/" + version + "/pages/" + page)
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"title\":\""
                        + title
                        + "\",\"slug\":\""
                        + slug
                        + "\",\"body\":\""
                        + body
                        + "\"}"))
        .andExpect(status().isOk());
  }

  private void publish(String cookie, String project, String version) throws Exception {
    mvc.perform(
            post("/api/projects/" + project + "/versions/" + version + "/publish")
                .cookie(session(cookie))
                .header("Host", "localhost"))
        .andExpect(status().isNoContent());
  }

  private void setVisibility(
      String cookie, String project, String version, String page, String visibility)
      throws Exception {
    mvc.perform(
            put("/api/projects/"
                    + project
                    + "/versions/"
                    + version
                    + "/pages/"
                    + page
                    + "/visibility")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"" + visibility + "\"}"))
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

  private void installV1Guards(UUID versionId, UUID projectId) {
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
            .formatted(versionId));
    jdbc.execute(
        """
        create or replace function faircopy_reject_project() returns trigger
        language plpgsql as $$
        begin
          if old.id = '%s'::uuid then
            raise exception 'touched project';
          end if;
          if tg_op = 'DELETE' then return old; end if;
          return new;
        end $$
        """
            .formatted(projectId));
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
    jdbc.execute(
        """
        create trigger faircopy_reject_project
        before update or delete on project
        for each row execute function faircopy_reject_project()
        """);
  }

  private void dropV1Guards() {
    for (String table :
        new String[] {
          "node", "node_draft", "node_snapshot", "spec", "operation_draft", "operation_snapshot"
        }) {
      jdbc.execute("drop trigger if exists faircopy_reject_v1 on " + table);
    }
    jdbc.execute("drop trigger if exists faircopy_reject_v1_version on product_version");
    jdbc.execute("drop trigger if exists faircopy_reject_project on project");
    jdbc.execute("drop function if exists faircopy_reject_v1()");
    jdbc.execute("drop function if exists faircopy_reject_project()");
  }

  private UUID orgId(String email) {
    return jdbc.queryForObject(
        """
        select m.org_id from org_membership m
        join app_user u on u.id = m.user_id
        where u.email = ?
        """,
        UUID.class,
        email);
  }

  private UUID orgIdOfCookie(String sessionId) {
    return jdbc.queryForObject(
        "select org_id from session where id = ?", UUID.class, UUID.fromString(sessionId));
  }

  private UUID userId(String sessionId) {
    return jdbc.queryForObject(
        "select user_id from session where id = ?", UUID.class, UUID.fromString(sessionId));
  }

  private static Cookie session(String id) {
    return new Cookie("fc_session", id);
  }

  private static String email() {
    return "user-" + UUID.randomUUID() + "@example.com";
  }

  private static String json(MvcResult result, String field) throws Exception {
    String body = result.getResponse().getContentAsString();
    String needle = "\"" + field + "\":\"";
    int start = body.indexOf(needle);
    assertThat(start).isGreaterThanOrEqualTo(0);
    int from = start + needle.length();
    return body.substring(from, body.indexOf('"', from));
  }
}
