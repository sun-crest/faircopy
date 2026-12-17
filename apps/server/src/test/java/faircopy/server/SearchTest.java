package faircopy.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 纵切 5：搜索。工作区限项目、跨版本、按角色合并草稿与快照；门户按主机解析组织，只返回当前版本已发布且公开的内容。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("api")
@Testcontainers
class SearchTest {

  private static final ObjectMapper JSON = new ObjectMapper();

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

  private static final String MERGE_OLD =
      """
      openapi: 3.0.3
      info:
        title: Merge API
        version: 1.0.0
      paths:
        /merge:
          get:
            operationId: mergeOperation
            summary: merge-token snapshot summary
            tags: [merge]
            responses:
              "200":
                description: ok
      """;

  private static final String MERGE_NEW =
      """
      openapi: 3.0.3
      info:
        title: Merge API
        version: 2.0.0
      paths:
        /merge:
          get:
            operationId: mergeOperation
            summary: merge-token draft summary
            tags: [merge]
            responses:
              "200":
                description: ok
      """;

  private static final String VISIBILITY_SPEC =
      """
      openapi: 3.0.3
      info:
        title: Visibility API
        version: 1.0.0
      paths:
        /shown:
          get:
            operationId: shownOperation
            summary: public-op-marker
            tags: [open]
            responses:
              "200":
                description: ok
        /hidden:
          get:
            operationId: hiddenOperation
            summary: hidden-op-marker
            tags: [secret]
            responses:
              "200":
                description: ok
      """;

  @Test
  void workspaceSearchCannotCrossOrganizationsOrProjects() throws Exception {
    String cookieA = register("Ann", "Org Search A");
    String projectA = createProject(cookieA, "Alpha", host("sea"));
    String versionA = createVersion(cookieA, projectA, "v1");
    createPage(cookieA, projectA, versionA, "Alpha Page", "alpha-page", "alpha-tenant-marker");
    String cookieB = register("Bea", "Org Search B");
    String projectB = createProject(cookieB, "Bravo", host("seb"));
    String versionB = createVersion(cookieB, projectB, "v1");
    createPage(cookieB, projectB, versionB, "Bravo Page", "bravo-page", "bravo-tenant-marker");

    MvcResult denied =
        mvc.perform(
                get("/api/projects/" + projectA + "/search")
                    .param("q", "alpha-tenant-marker")
                    .cookie(session(cookieB))
                    .header("Host", "localhost"))
            .andReturn();
    assertThat(denied.getResponse().getStatus()).isEqualTo(404);
    assertThat(denied.getResponse().getContentAsString())
        .doesNotContain("Alpha Page")
        .doesNotContain("alpha-tenant-marker");

    JsonNode own = workspaceSearch(cookieA, projectA, "alpha-tenant-marker");
    assertThat(own.path("pages")).hasSize(1);
    assertThat(own.path("pages").get(0).path("title").asString()).isEqualTo("Alpha Page");
    assertThat(own.path("operations")).isEmpty();

    JsonNode foreign = workspaceSearch(cookieA, projectA, "bravo-tenant-marker");
    assertThat(foreign.path("pages")).isEmpty();
    assertThat(foreign.path("operations")).isEmpty();

    // 同一组织的另一个项目也不进当前项目的搜索。
    String projectA2 = createProject(cookieA, "Alpha Two", host("sea2"));
    String versionA2 = createVersion(cookieA, projectA2, "v1");
    createPage(
        cookieA, projectA2, versionA2, "Same Org Page", "same-org-page", "same-org-project-marker");
    assertThat(workspaceSearch(cookieA, projectA, "same-org-project-marker").path("pages"))
        .isEmpty();
    assertThat(workspaceSearch(cookieA, projectA2, "same-org-project-marker").path("pages"))
        .hasSize(1);
  }

  @Test
  void workspaceSearchSpansVersionsAndLabelsEachHit() throws Exception {
    String cookie = register("Zoe", "Org Search Versions");
    String project = createProject(cookie, "Versions", host("sve"));
    String v1 = createVersion(cookie, project, "v1");
    String v2 = createVersion(cookie, project, "v2");
    createPage(cookie, project, v1, "V1 Page", "v1-page", "cross-version-marker one");
    createPage(cookie, project, v2, "V2 Page", "v2-page", "cross-version-marker two");

    JsonNode hits = workspaceSearch(cookie, project, "cross-version-marker");
    assertThat(hits.path("pages")).hasSize(2);
    assertThat(JSON.writeValueAsString(hits.path("pages")))
        .contains("\"versionLabel\":\"v1\"")
        .contains("\"versionLabel\":\"v2\"")
        .contains("/versions/" + v1 + "/pages/")
        .contains("/versions/" + v2 + "/pages/");
  }

  @Test
  void workspaceSearchShowsDraftsToWritersAndOnlySnapshotsToReaders() throws Exception {
    String cookie = register("Cara", "Org Search Roles");
    String project = createProject(cookie, "Roles", host("ser"));
    String version = createVersion(cookie, project, "v1");
    createPage(cookie, project, version, "Role Page", "role-page", "role-snapshot-marker");
    publish(cookie, project, version);
    updatePage(
        cookie,
        project,
        version,
        pageNode(project, version, "role-page").toString(),
        "Role Page",
        "role-page",
        "role-draft-marker");
    createPage(cookie, project, version, "Draft Only", "draft-only", "draft-only-marker");

    // 同一节点以草稿文本为准：快照里有的词，在草稿改掉后不再命中。
    assertThat(workspaceSearch(cookie, project, "role-snapshot-marker").path("pages")).isEmpty();
    JsonNode draftHit = workspaceSearch(cookie, project, "role-draft-marker");
    assertThat(draftHit.path("pages")).hasSize(1);
    assertThat(draftHit.path("pages").get(0).path("source").asString()).isEqualTo("draft");
    assertThat(draftHit.path("pages").get(0).path("snippet").asString())
        .contains("role-draft-marker");
    assertThat(workspaceSearch(cookie, project, "draft-only-marker").path("pages")).hasSize(1);

    setProjectRole(cookie, project, null);
    assertThat(workspaceSearch(cookie, project, "role-draft-marker").path("pages")).isEmpty();
    assertThat(workspaceSearch(cookie, project, "draft-only-marker").path("pages")).isEmpty();
    JsonNode snapshotHit = workspaceSearch(cookie, project, "role-snapshot-marker");
    assertThat(snapshotHit.path("pages")).hasSize(1);
    assertThat(snapshotHit.path("pages").get(0).path("source").asString()).isEqualTo("published");
    assertThat(snapshotHit.path("pages").get(0).path("snippet").asString())
        .contains("role-snapshot-marker")
        .doesNotContain("role-draft-marker");
  }

  @Test
  void removedDraftStillAppearsFromSnapshotAndCanBeOpened() throws Exception {
    String cookie = register("Drew", "Org Search Removed");
    String project = createProject(cookie, "Retired", host("srm"));
    String version = createVersion(cookie, project, "v1");
    String page =
        createPage(cookie, project, version, "Retired Page", "retired-page", "retired-marker");
    publish(cookie, project, version);
    jdbc.update(
        "update node_draft set removed_at = now() where node_id = ?", UUID.fromString(page));

    JsonNode writer = workspaceSearch(cookie, project, "retired-marker");
    assertThat(writer.path("pages")).hasSize(1);
    assertThat(writer.path("pages").get(0).path("title").asString()).isEqualTo("Retired Page");
    assertThat(writer.path("pages").get(0).path("source").asString()).isEqualTo("published");

    MvcResult opened =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/published/" + page)
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(opened.getResponse().getContentAsString()).contains("retired-marker");

    setProjectRole(cookie, project, null);
    JsonNode reader = workspaceSearch(cookie, project, "retired-marker");
    assertThat(reader.path("pages")).hasSize(1);
    assertThat(reader.path("pages").get(0).path("source").asString()).isEqualTo("published");
    mvc.perform(
            get("/api/projects/" + project + "/versions/" + version + "/published/" + page)
                .cookie(session(cookie))
                .header("Host", "localhost"))
        .andExpect(status().isOk());

    String otherOrg = register("Otto", "Org Search Other");
    MvcResult foreign =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/published/" + page)
                    .cookie(session(otherOrg))
                    .header("Host", "localhost"))
            .andReturn();
    assertThat(foreign.getResponse().getStatus()).isEqualTo(404);
    assertThat(foreign.getResponse().getContentAsString()).doesNotContain("retired-marker");
  }

  @Test
  void operationsMergeDraftOverSnapshotAndPublishFreezesThem() throws Exception {
    String cookie = register("Eve", "Org Search Merge");
    String project = createProject(cookie, "Merge", host("smg"));
    String version = createVersion(cookie, project, "v1");
    String specId = importSpec(cookie, project, version, MERGE_OLD, null);
    publish(cookie, project, version);
    setVisibility(cookie, project, version, groupNode(specId, "merge"), "public");
    setLatest(cookie, project, version);

    importSpec(cookie, project, version, MERGE_NEW, specId);

    JsonNode writer = workspaceSearch(cookie, project, "merge-token");
    assertThat(writer.path("operations")).hasSize(1);
    assertThat(writer.path("operations").get(0).path("summary").asString())
        .isEqualTo("merge-token draft summary");
    assertThat(writer.path("operations").get(0).path("source").asString()).isEqualTo("draft");

    setProjectRole(cookie, project, null);
    JsonNode reader = workspaceSearch(cookie, project, "merge-token");
    assertThat(reader.path("operations")).hasSize(1);
    assertThat(reader.path("operations").get(0).path("summary").asString())
        .isEqualTo("merge-token snapshot summary");
    assertThat(reader.path("operations").get(0).path("source").asString()).isEqualTo("published");

    String host = hostOf(cookie, project);
    JsonNode portal = portalSearch(host, null, "merge-token");
    assertThat(portal.path("results").path("operations")).hasSize(1);
    assertThat(portal.path("results").path("operations").get(0).path("summary").asString())
        .isEqualTo("merge-token snapshot summary");

    setProjectRole(cookie, project, "editor");
    publish(cookie, project, version);
    JsonNode republished = portalSearch(host, null, "merge-token");
    assertThat(republished.path("results").path("operations")).hasSize(1);
    assertThat(republished.path("results").path("operations").get(0).path("summary").asString())
        .isEqualTo("merge-token draft summary");
  }

  @Test
  void portalSearchOnlyReturnsPublishedPublicContentFromTheSelectedVersion() throws Exception {
    String cookie = register("Fay", "Org Search Portal");
    String project = createProject(cookie, "Portal Search", host("sps"));
    String version = createVersion(cookie, project, "v1");
    String publicPage =
        createPage(cookie, project, version, "Public Page", "public-page", "public-page-marker");
    createPage(cookie, project, version, "Internal Page", "internal-page", "internal-page-marker");
    String specId = importSpec(cookie, project, version, VISIBILITY_SPEC, null);
    publish(cookie, project, version);
    setVisibility(cookie, project, version, UUID.fromString(publicPage), "public");
    setVisibility(cookie, project, version, groupNode(specId, "open"), "public");
    setLatest(cookie, project, version);
    createPage(cookie, project, version, "Draft Page", "draft-page", "draft-page-marker");

    String host = hostOf(cookie, project);
    JsonNode publicHit = portalSearch(host, null, "public-page-marker");
    assertThat(publicHit.path("version").asString()).isEqualTo("v1");
    assertThat(publicHit.path("results").path("pages")).hasSize(1);
    assertThat(publicHit.path("results").path("pages").get(0).path("title").asString())
        .isEqualTo("Public Page");
    assertThat(publicHit.path("results").path("pages").get(0).path("url").asString())
        .isEqualTo("/v/v1/public-page");

    assertThat(portalSearch(host, null, "internal-page-marker").path("results").path("pages"))
        .isEmpty();
    assertThat(portalSearch(host, null, "draft-page-marker").path("results").path("pages"))
        .isEmpty();
    assertThat(portalSearch(host, null, "hidden-op-marker").path("results").path("operations"))
        .isEmpty();

    JsonNode operationHit = portalSearch(host, null, "public-op-marker");
    assertThat(operationHit.path("results").path("operations")).hasSize(1);
    JsonNode operation = operationHit.path("results").path("operations").get(0);
    assertThat(operation.path("method").asString()).isEqualTo("GET");
    assertThat(operation.path("path").asString()).isEqualTo("/shown");
    assertThat(operation.path("groupTitle").asString()).isEqualTo("open");
    assertThat(operation.path("versionLabel").asString()).isEqualTo("v1");
    assertThat(operation.path("url").asString()).startsWith("/v/v1/open#operation-get-shown-");

    MvcResult unpublish =
        mvc.perform(
                post("/api/projects/"
                        + project
                        + "/versions/"
                        + version
                        + "/pages/"
                        + groupNode(specId, "open")
                        + "/unpublish")
                    .cookie(session(cookie))
                    .header("Host", "localhost"))
            .andExpect(status().isNoContent())
            .andReturn();
    assertThat(unpublish.getResponse().getStatus()).isEqualTo(204);
    assertThat(portalSearch(host, null, "public-op-marker").path("results").path("operations"))
        .isEmpty();
    assertThat(portalSearch(host, null, "public-page-marker").path("results").path("pages"))
        .hasSize(1);

    String v2 = createVersion(cookie, project, "v2");
    String v2Page = createPage(cookie, project, v2, "V2 Page", "v2-page", "v2-marker");
    setVisibility(cookie, project, v2, UUID.fromString(v2Page), "public");
    publish(cookie, project, v2);

    assertThat(portalSearch(host, null, "v2-marker").path("results").path("pages")).isEmpty();
    JsonNode v2Search = portalSearch(host, "v2", "v2-marker");
    assertThat(v2Search.path("version").asString()).isEqualTo("v2");
    assertThat(v2Search.path("results").path("pages")).hasSize(1);
    assertThat(v2Search.path("results").path("pages").get(0).path("url").asString())
        .isEqualTo("/v/v2/v2-page");

    String unpublished = createVersion(cookie, project, "v3");
    createPage(cookie, project, unpublished, "V3 Page", "v3-page", "v3-marker");
    assertThat(portalSearchStatus(host, "v3", "v3-marker")).isEqualTo(404);
  }

  @Test
  void portalSearchResolvesOrganizationFromHostAndHidesFailures() throws Exception {
    String cookieA = register("Gus", "Org Host A");
    String projectA = createProject(cookieA, "Host A", host("sha"));
    String versionA = createVersion(cookieA, projectA, "v1");
    String pageA = createPage(cookieA, projectA, versionA, "A Page", "a-page", "host-a-marker");
    publish(cookieA, projectA, versionA);
    setVisibility(cookieA, projectA, versionA, UUID.fromString(pageA), "public");
    setLatest(cookieA, projectA, versionA);

    String cookieB = register("Hana", "Org Host B");
    String projectB = createProject(cookieB, "Host B", host("shb"));
    String versionB = createVersion(cookieB, projectB, "v1");
    String pageB = createPage(cookieB, projectB, versionB, "B Page", "b-page", "host-b-marker");
    publish(cookieB, projectB, versionB);
    setVisibility(cookieB, projectB, versionB, UUID.fromString(pageB), "public");
    setLatest(cookieB, projectB, versionB);

    String hostA = hostOf(cookieA, projectA);
    String hostB = hostOf(cookieB, projectB);
    assertThat(portalSearch(hostA, null, "host-a-marker").path("results").path("pages")).hasSize(1);
    assertThat(portalSearch(hostA, null, "host-b-marker").path("results").path("pages")).isEmpty();
    assertThat(portalSearch(hostB, null, "host-a-marker").path("results").path("pages")).isEmpty();

    // 同一组织的另一个项目也不进当前主机的搜索。
    String projectA2 = createProject(cookieA, "Host A2", host("sha2"));
    String versionA2 = createVersion(cookieA, projectA2, "v1");
    String pageA2 =
        createPage(cookieA, projectA2, versionA2, "A2 Page", "a2-page", "same-org-other-marker");
    publish(cookieA, projectA2, versionA2);
    setVisibility(cookieA, projectA2, versionA2, UUID.fromString(pageA2), "public");
    setLatest(cookieA, projectA2, versionA2);
    String hostA2 = hostOf(cookieA, projectA2);
    assertThat(portalSearch(hostA, null, "same-org-other-marker").path("results").path("pages"))
        .isEmpty();
    assertThat(portalSearch(hostA2, null, "same-org-other-marker").path("results").path("pages"))
        .hasSize(1);

    // 门户是匿名的：带 A 的会话访问 B 的主机，仍按 B 的主机解析。
    JsonNode bHostWithASession =
        JSON.readTree(
            mvc.perform(
                    get("/api/portal/search")
                        .param("q", "host-b-marker")
                        .cookie(session(cookieA))
                        .header("Host", hostB))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    assertThat(bHostWithASession.path("results").path("pages")).hasSize(1);

    String emptyProject = createProject(cookieA, "Empty", host("she"));
    MvcResult unknown = portalSearchRaw("missing-" + host("x"), null, "host-a-marker");
    MvcResult noPublicContent = portalSearchRaw(hostOf(cookieA, emptyProject), null, "anything");
    assertThat(unknown.getResponse().getStatus()).isEqualTo(404);
    assertThat(noPublicContent.getResponse().getStatus()).isEqualTo(404);
    assertThat(unknown.getResponse().getContentAsString())
        .isEqualTo(noPublicContent.getResponse().getContentAsString())
        .doesNotContain("Host A")
        .doesNotContain("host-a-marker");
  }

  @Test
  void searchHandlesEmptyAndHostileQueriesWithoutFailing() throws Exception {
    String cookie = register("Ivy", "Org Search Input");
    String project = createProject(cookie, "Input", host("sin"));
    String version = createVersion(cookie, project, "v1");
    String page = createPage(cookie, project, version, "Pets Guide", "pets", "pets guide body");
    publish(cookie, project, version);
    setVisibility(cookie, project, version, UUID.fromString(page), "public");
    setLatest(cookie, project, version);
    String host = hostOf(cookie, project);

    for (String query : new String[] {"", "   ", "\"", "&", "!!!", "\"pets\" & toys", "-", "OR"}) {
      JsonNode result = workspaceSearch(cookie, project, query);
      assertThat(result.path("pages")).isEmpty();
      assertThat(result.path("operations")).isEmpty();
      JsonNode portal = portalSearch(host, null, query);
      assertThat(portal.path("results").path("pages")).isEmpty();
      assertThat(portal.path("results").path("operations")).isEmpty();
    }

    String longQuery = "a".repeat(5000);
    assertThat(workspaceSearch(cookie, project, longQuery).path("pages")).isEmpty();
    assertThat(portalSearch(host, null, longQuery).path("results").path("pages")).isEmpty();
    assertThat(workspaceSearch(cookie, project, "pets").path("pages")).hasSize(1);
    assertThat(portalSearch(host, null, "pets").path("results").path("pages")).hasSize(1);

    // NUL 不能进入 PostgreSQL 文本参数；归一化后应当按剩下的文本正常搜索，而不是 500。
    assertThat(workspaceSearch(cookie, project, "pets\u0000").path("pages")).hasSize(1);
    assertThat(portalSearch(host, null, "pets\u0000").path("results").path("pages")).hasSize(1);
  }

  @Test
  void searchMatchesChineseTitlesAndBodyAndCapsSnippets() throws Exception {
    String cookie = register("Lin", "Org Search Chinese");
    String project = createProject(cookie, "Chinese", host("szh"));
    String version = createVersion(cookie, project, "v1");
    String publicPage =
        createPage(
            cookie,
            project,
            version,
            "公开入门指南",
            "public-guide",
            "发布之后门户只显示公开内容。" + "正文".repeat(2000));
    createPage(cookie, project, version, "内部发布手册", "internal-guide", "内部正文");
    publish(cookie, project, version);
    setVisibility(cookie, project, version, UUID.fromString(publicPage), "public");
    setLatest(cookie, project, version);
    String host = hostOf(cookie, project);

    // 中文没有空格，仍要能按标题和正文子串命中。
    JsonNode titleHit = workspaceSearch(cookie, project, "入门指南");
    assertThat(titleHit.path("pages")).hasSize(1);
    assertThat(titleHit.path("pages").get(0).path("title").asString()).isEqualTo("公开入门指南");
    assertThat(titleHit.path("pages").get(0).path("snippet").asString()).contains("公开入门指南");

    JsonNode bodyHit = workspaceSearch(cookie, project, "门户");
    assertThat(bodyHit.path("pages")).hasSize(1);
    String snippet = bodyHit.path("pages").get(0).path("snippet").asString();
    assertThat(snippet).contains("门户");
    assertThat(snippet.codePointCount(0, snippet.length())).isLessThanOrEqualTo(162);

    setProjectRole(cookie, project, null);
    assertThat(workspaceSearch(cookie, project, "入门指南").path("pages")).hasSize(1);
    assertThat(workspaceSearch(cookie, project, "内部发布").path("pages")).hasSize(1);

    JsonNode portalTitle = portalSearch(host, null, "入门指南");
    assertThat(portalTitle.path("results").path("pages")).hasSize(1);
    assertThat(portalTitle.path("results").path("pages").get(0).path("snippet").asString())
        .contains("公开入门指南");
    assertThat(portalSearch(host, null, "内部发布").path("results").path("pages")).isEmpty();
  }

  @Test
  void searchMarksResultsTruncatedAtTwentyPerType() throws Exception {
    String cookie = register("Mia", "Org Search Truncation");
    String project = createProject(cookie, "Truncated", host("str"));
    String version = createVersion(cookie, project, "v1");
    for (int i = 0; i < 21; i++) {
      createPage(cookie, project, version, "Truncated " + i, "truncated-" + i, "truncatedmarker");
    }
    JsonNode results = workspaceSearch(cookie, project, "truncatedmarker");
    assertThat(results.path("pages")).hasSize(20);
    assertThat(results.path("truncated").asBoolean()).isTrue();
  }

  @Test
  void longChineseBodySavesPublishesAndIndexesTheTailEnglish() throws Exception {
    String cookie = register("Nora", "Org Search Long");
    String project = createProject(cookie, "Long", host("sln"));
    String version = createVersion(cookie, project, "v1");
    String frontMarker = "龍龘龜龢";
    String backMarker = "龎龙龝龣";
    String englishMarker = "tailenglishmarker";
    Random random = new Random(20261217L);
    StringBuilder middle = new StringBuilder(80_000);
    int first = 0x4E00;
    int span = 0x9F00 - first;
    for (int i = 0; i < 80_000; i++) {
      middle.append((char) (first + random.nextInt(span)));
    }
    String body = frontMarker + middle + backMarker + " " + englishMarker;

    String page = createPage(cookie, project, version, "Long Body", "long-body", body);
    assertThat(page).isNotBlank();
    publish(cookie, project, version);

    JsonNode front = workspaceSearch(cookie, project, frontMarker);
    assertThat(front.path("pages")).hasSize(1);
    assertThat(front.path("pages").get(0).path("title").asString()).isEqualTo("Long Body");

    // 2 万字符之后的二字组不入向量；整篇中文又超过 simple 单词元上限，因此允许搜不到。
    JsonNode back = workspaceSearch(cookie, project, backMarker);
    assertThat(back.path("pages")).isEmpty();

    // 整篇原文的 simple 向量仍保留，中文长文后面的英文词可以命中。
    JsonNode tail = workspaceSearch(cookie, project, englishMarker);
    assertThat(tail.path("pages")).hasSize(1);
  }

  private JsonNode workspaceSearch(String cookie, String project, String query) throws Exception {
    MockHttpServletRequestBuilder request =
        get("/api/projects/" + project + "/search")
            .cookie(session(cookie))
            .header("Host", "localhost");
    if (query != null) {
      request.param("q", query);
    }
    return JSON.readTree(
        mvc.perform(request)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString());
  }

  private JsonNode portalSearch(String host, String version, String query) throws Exception {
    MvcResult result = portalSearchRaw(host, version, query);
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    return JSON.readTree(result.getResponse().getContentAsString());
  }

  private int portalSearchStatus(String host, String version, String query) throws Exception {
    return portalSearchRaw(host, version, query).getResponse().getStatus();
  }

  private MvcResult portalSearchRaw(String host, String version, String query) throws Exception {
    MockHttpServletRequestBuilder request = get("/api/portal/search").header("Host", host);
    if (version != null) {
      request.param("version", version);
    }
    if (query != null) {
      request.param("q", query);
    }
    return mvc.perform(request).andReturn();
  }

  private String register(String name, String org) throws Exception {
    String email = "user-" + UUID.randomUUID() + "@example.com";
    MvcResult result =
        mvc.perform(
                post("/api/register")
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        JSON.writeValueAsString(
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
                    .content(JSON.writeValueAsString(Map.of("name", name, "hostLabel", host))))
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
                    .content(JSON.writeValueAsString(Map.of("label", label))))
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
                        JSON.writeValueAsString(
                            Map.of("title", title, "slug", slug, "body", body))))
            .andExpect(status().isOk())
            .andReturn();
    return json(result, "nodeId");
  }

  private void updatePage(
      String cookie,
      String project,
      String version,
      String nodeId,
      String title,
      String slug,
      String body)
      throws Exception {
    mvc.perform(
            put("/api/projects/" + project + "/versions/" + version + "/pages/" + nodeId)
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    JSON.writeValueAsString(Map.of("title", title, "slug", slug, "body", body))))
        .andExpect(status().isOk());
  }

  private String importSpec(
      String cookie, String project, String version, String document, String specId)
      throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("document", document);
    if (specId != null) {
      body.put("specId", specId);
    }
    MvcResult result =
        mvc.perform(
                post("/api/projects/" + project + "/versions/" + version + "/specs")
                    .cookie(session(cookie))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsString(body)))
            .andExpect(status().isOk())
            .andReturn();
    return json(result, "specId");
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
                .content(JSON.writeValueAsString(Map.of("visibility", visibility))))
        .andExpect(status().isNoContent());
  }

  private void setLatest(String cookie, String project, String version) throws Exception {
    mvc.perform(
            post("/api/projects/" + project + "/latest")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("versionId", version))))
        .andExpect(status().isNoContent());
  }

  private void setProjectRole(String cookie, String project, String role) {
    UUID orgId = orgIdOfCookie(cookie);
    UUID projectId = UUID.fromString(project);
    UUID userId = userIdOfCookie(cookie);
    jdbc.update(
        "delete from project_membership where org_id = ? and project_id = ? and user_id = ?",
        orgId,
        projectId,
        userId);
    if (role != null) {
      jdbc.update(
          """
          insert into project_membership (org_id, project_id, user_id, role)
          values (?, ?, ?, ?)
          """,
          orgId,
          projectId,
          userId,
          role);
    }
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

  private UUID orgIdOfCookie(String sessionId) {
    return jdbc.queryForObject(
        "select org_id from session where id = ?", UUID.class, UUID.fromString(sessionId));
  }

  private UUID userIdOfCookie(String sessionId) {
    return jdbc.queryForObject(
        "select user_id from session where id = ?", UUID.class, UUID.fromString(sessionId));
  }

  private static String host(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  private static Cookie session(String id) {
    return new Cookie("fc_session", id);
  }

  private static String json(MvcResult result, String field) throws Exception {
    Object value = JSON.readValue(result.getResponse().getContentAsString(), Map.class).get(field);
    assertThat(value).isNotNull();
    return String.valueOf(value);
  }
}
