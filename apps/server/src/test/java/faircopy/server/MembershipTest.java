package faircopy.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.kagkarlsson.scheduler.Scheduler;
import faircopy.org.AuthorNames;
import faircopy.org.InvitationLetter;
import faircopy.org.InvitationMail;
import faircopy.org.InvitationMailTasks;
import faircopy.org.InvitationWorkers;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.sql.DataSource;
import org.jooq.DSLContext;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("api")
@Testcontainers
class MembershipTest {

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
  @Autowired DataSource dataSource;
  @Autowired DSLContext dsl;

  @Test
  void existingAccountJoinsImmediatelyAndCanSwitchOrganizations() throws Exception {
    String owner = register("Ada", "Ada Org");
    String memberEmail = email();
    String member = register(memberEmail, "Bea", "Bea Org");
    MvcResult invited =
        mvc.perform(
                post("/api/invitations")
                    .cookie(session(owner))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + memberEmail + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(invited.getResponse().getContentAsString()).contains("\"joined\":true");
    UUID orgId = orgIdOf(owner);
    assertThat(role(orgId, memberEmail)).isEqualTo("member");
    assertThat(projectRoles(orgId, memberEmail)).isZero();
    mvc.perform(
            post("/api/invitations")
                .cookie(session(owner))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + memberEmail + "\"}"))
        .andExpect(status().isConflict());

    String loggedIn = login(memberEmail);
    String organizations =
        mvc.perform(get("/api/organizations").cookie(session(loggedIn)).header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(organizations).contains("Ada Org").contains("Bea Org");
    MvcResult switched =
        mvc.perform(
                post("/api/session/organization")
                    .cookie(session(loggedIn))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"organizationId\":\"" + orgId + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(switched.getResponse().getContentAsString())
        .contains("Ada Org")
        .contains("\"orgRole\":\"member\"");
    assertThat(orgIdOf(loggedIn)).isEqualTo(orgId);
    mvc.perform(
            post("/api/session/organization")
                .cookie(session(loggedIn))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"organizationId\":\"" + UUID.randomUUID() + "\"}"))
        .andExpect(status().isNotFound());
  }

  @Test
  void missingAccountIsNotAMemberUntilRegistrationAndDoesNotCreateAnOrganization()
      throws Exception {
    String owner = register("Ada", "Ada Org");
    UUID orgId = orgIdOf(owner);
    int organizations = count("select count(*) from organization");
    String email = email();
    String invitation = invite(owner, email);
    assertThat(count("select count(*) from app_user where email = ?", email)).isZero();
    assertThat(
            count(
                "select count(*) from org_membership m join app_user u on u.id = m.user_id where u.email = ?",
                email))
        .isZero();
    String preview =
        mvc.perform(get("/api/invitations/" + invitation).header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(preview).contains(email).contains("Ada Org");

    MvcResult joined =
        mvc.perform(
                post("/api/register")
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"invitationId":"%s","password":"password-1","displayName":"Cora"}
                        """
                            .formatted(invitation)))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(joined.getResponse().getContentAsString())
        .contains("Ada Org")
        .contains("\"orgRole\":\"member\"")
        .doesNotContain("\"orgRole\":\"owner\"");
    assertThat(count("select count(*) from organization")).isEqualTo(organizations);
    assertThat(role(orgId, email)).isEqualTo("member");
    assertThat(orgIdOf(cookie(joined))).isEqualTo(orgId);
    assertThat(
            jdbc.queryForObject(
                "select consumed_at is not null from invitation where id = ?",
                Boolean.class,
                UUID.fromString(invitation)))
        .isTrue();
    mvc.perform(
            post("/api/register")
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"invitationId":"%s","password":"password-1","displayName":"Cora"}
                    """
                        .formatted(invitation)))
        .andExpect(status().isNotFound());
  }

  @Test
  void invitationAndMailTaskCommitTogetherAndTheWorkerSends() throws Exception {
    String owner = register("Ada", "Ada Org");
    String pending = email();
    int tasks = count("select count(*) from scheduled_tasks");
    install("faircopy_fail_invitation", "invitation", "insert");
    try {
      mvc.perform(
              post("/api/invitations")
                  .cookie(session(owner))
                  .header("Host", "localhost")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"email\":\"" + pending + "\"}"))
          .andExpect(status().isInternalServerError());
      assertThat(count("select count(*) from invitation where email = ?", pending)).isZero();
      assertThat(count("select count(*) from scheduled_tasks")).isEqualTo(tasks);
    } finally {
      drop("faircopy_fail_invitation", "invitation");
    }

    String memberEmail = email();
    register(memberEmail, "Bea", "Bea Org");
    UUID orgId = orgIdOf(owner);
    install("faircopy_fail_task", "scheduled_tasks", "insert");
    try {
      mvc.perform(
              post("/api/invitations")
                  .cookie(session(owner))
                  .header("Host", "localhost")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"email\":\"" + memberEmail + "\"}"))
          .andExpect(status().isInternalServerError());
      assertThat(count("select count(*) from invitation where email = ?", memberEmail)).isZero();
      assertThat(roleCount(orgId, memberEmail)).isZero();
      assertThat(count("select count(*) from scheduled_tasks")).isEqualTo(tasks);
    } finally {
      drop("faircopy_fail_task", "scheduled_tasks");
    }

    String invitation = invite(owner, memberEmail);
    assertThat(role(orgId, memberEmail)).isEqualTo("member");
    assertThat(
            jdbc.queryForObject(
                "select picked from scheduled_tasks where task_name = ? and task_instance = ?",
                Boolean.class,
                InvitationMailTasks.NAME,
                invitation))
        .isFalse();
    List<InvitationLetter> sent = new CopyOnWriteArrayList<>();
    Scheduler scheduler =
        InvitationWorkers.create(
            dataSource, InvitationMailTasks.task(new InvitationMail(dsl, sent::add)));
    scheduler.start();
    try {
      long deadline = System.nanoTime() + 8_000_000_000L;
      while (sent.stream()
          .noneMatch(letter -> invitation.equals(letter.invitationId().toString()))) {
        if (System.nanoTime() > deadline) {
          throw new AssertionError(jdbc.queryForList("select * from scheduled_tasks").toString());
        }
        Thread.sleep(50);
      }
    } finally {
      scheduler.stop();
    }
    InvitationLetter letter =
        sent.stream()
            .filter(item -> invitation.equals(item.invitationId().toString()))
            .findFirst()
            .orElseThrow();
    assertThat(letter.email()).isEqualTo(memberEmail);
    assertThat(letter.organizationName()).isEqualTo("Ada Org");
    assertThat(letter.accountExists()).isTrue();
    assertThat(count("select count(*) from scheduled_tasks where task_instance = ?", invitation))
        .isZero();
  }

  @Test
  void removalDeletesTheOrgSessionAndRollsBackWithIt() throws Exception {
    String owner = register("Ada", "Ada Org");
    String project = createProject(owner, "Ada Docs", host());
    String version = createVersion(owner, project, "v1");
    String page = createPage(owner, project, version, "Secret", "secret", "secret-from-a");
    publish(owner, project, version);
    String memberEmail = email();
    String member = register(memberEmail, "Bea", "Bea Org");
    invite(owner, memberEmail);
    UUID orgId = orgIdOf(owner);
    String inside = login(memberEmail);
    switchTo(inside, orgId);
    mvc.perform(get("/api/projects/" + project).cookie(session(inside)).header("Host", "localhost"))
        .andExpect(status().isOk());
    String outsider = register("Cora", "Cora Org");
    MvcResult hidden =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/pages/" + page)
                    .cookie(session(outsider))
                    .header("Host", "localhost"))
            .andExpect(status().isNotFound())
            .andReturn();
    assertThat(hidden.getResponse().getContentAsString()).doesNotContain("secret-from-a");

    install("faircopy_fail_session_delete", "session", "delete");
    try {
      mvc.perform(
              delete("/api/members/" + userId(memberEmail))
                  .cookie(session(owner))
                  .header("Host", "localhost"))
          .andExpect(status().isInternalServerError());
      assertThat(role(orgId, memberEmail)).isEqualTo("member");
      assertThat(count("select count(*) from session where id = ?::uuid", inside)).isEqualTo(1);
      mvc.perform(get("/api/projects").cookie(session(inside)).header("Host", "localhost"))
          .andExpect(status().isOk());
    } finally {
      drop("faircopy_fail_session_delete", "session");
    }

    mvc.perform(
            delete("/api/members/" + userId(memberEmail))
                .cookie(session(owner))
                .header("Host", "localhost"))
        .andExpect(status().isNoContent());
    assertThat(roleCount(orgId, memberEmail)).isZero();
    assertThat(count("select count(*) from session where id = ?::uuid", inside)).isZero();
    assertThat(
            count(
                "select count(*) from session where org_id = ? and user_id = ?",
                orgId,
                userId(memberEmail)))
        .isZero();
    mvc.perform(get("/api/projects").cookie(session(inside)).header("Host", "localhost"))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/me").cookie(session(inside)).header("Host", "localhost"))
        .andExpect(status().isUnauthorized());
    assertThat(
            jdbc.queryForObject(
                "select body from node_draft where node_id = ?",
                String.class,
                UUID.fromString(page)))
        .isEqualTo("secret-from-a");
  }

  @Test
  void internalReaderCannotSeeDraftsUntilGivenEditorAndRemovedAuthorKeepsThePage()
      throws Exception {
    String owner = register("Ada", "Ada Org");
    String project = createProject(owner, "Ada Docs", host());
    String version = createVersion(owner, project, "v1");
    String published = createPage(owner, project, version, "Guide", "guide", "published-body");
    publish(owner, project, version);
    updatePage(owner, project, version, published, "Guide", "guide", "draft-body");
    String readerEmail = email();
    register(readerEmail, "Bea", "Bea Org");
    invite(owner, readerEmail);
    UUID orgId = orgIdOf(owner);
    String reader = login(readerEmail);
    switchTo(reader, orgId);

    String publishedView = versionJson(reader, project, version);
    assertThat(publishedView).contains("\"access\":\"published\"").contains("published-body");
    assertThat(publishedView).doesNotContain("draft-body");
    mvc.perform(
            get("/api/projects/" + project + "/versions/" + version + "/pages/" + published)
                .cookie(session(reader))
                .header("Host", "localhost"))
        .andExpect(status().isNotFound());
    mvc.perform(
            post("/api/invitations")
                .cookie(session(reader))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"someone@example.com\"}"))
        .andExpect(status().isForbidden());

    assign(owner, project, userId(readerEmail), "editor");
    String draftView = versionJson(reader, project, version);
    assertThat(draftView).contains("\"access\":\"draft\"").contains("draft-body");
    String preview =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/pages/" + published)
                    .cookie(session(reader))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(preview).contains("draft-body").contains("\"authorName\":\"Ada\"");
    mvc.perform(
            put("/api/projects/" + project + "/members/" + userId(ownerEmail(owner)))
                .cookie(session(reader))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"editor\"}"))
        .andExpect(status().isForbidden());

    String written = createPage(reader, project, version, "Note", "note", "kept-body");
    UUID authorId = userId(readerEmail);
    mvc.perform(
            delete("/api/members/" + authorId).cookie(session(owner)).header("Host", "localhost"))
        .andExpect(status().isNoContent());
    mvc.perform(get("/api/projects").cookie(session(reader)).header("Host", "localhost"))
        .andExpect(status().isUnauthorized());
    String kept =
        mvc.perform(
                get("/api/projects/" + project + "/versions/" + version + "/pages/" + written)
                    .cookie(session(owner))
                    .header("Host", "localhost"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(kept).contains("kept-body").contains(AuthorNames.REMOVED);
    assertThat(
            jdbc.queryForObject(
                "select created_by from node where id = ?", UUID.class, UUID.fromString(written)))
        .isEqualTo(authorId);
    assertThat(
            jdbc.queryForObject(
                "select body from node_draft where node_id = ?",
                String.class,
                UUID.fromString(written)))
        .isEqualTo("kept-body");
  }

  @Test
  void ownershipTransferAndProjectAdminAssignmentStayInsideTheRules() throws Exception {
    String owner = register("Ada", "Ada Org");
    String project = createProject(owner, "Ada Docs", host());
    String firstEmail = email();
    String secondEmail = email();
    register(firstEmail, "Bea", "Bea Org");
    register(secondEmail, "Cora", "Cora Org");
    invite(owner, firstEmail);
    invite(owner, secondEmail);
    UUID orgId = orgIdOf(owner);
    String first = login(firstEmail);
    switchTo(first, orgId);
    mvc.perform(
            post("/api/organization/owner")
                .cookie(session(first))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"" + userId(secondEmail) + "\"}"))
        .andExpect(status().isForbidden());

    assign(owner, project, userId(firstEmail), "project_admin");
    assign(first, project, userId(secondEmail), "editor");
    assertThat(projectRole(orgId, project, secondEmail)).isEqualTo("editor");
    mvc.perform(
            post("/api/invitations")
                .cookie(session(first))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"extra@example.com\"}"))
        .andExpect(status().isForbidden());
    assign(owner, project, userId(secondEmail), "reader");
    assertThat(projectRoles(orgId, secondEmail)).isZero();

    mvc.perform(
            post("/api/organization/owner")
                .cookie(session(owner))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"" + userId(firstEmail) + "\"}"))
        .andExpect(status().isNoContent());
    assertThat(
            count("select count(*) from org_membership where org_id = ? and role = 'owner'", orgId))
        .isEqualTo(1);
    assertThat(role(orgId, firstEmail)).isEqualTo("owner");
    assertThat(role(orgId, ownerEmail(owner))).isEqualTo("org_admin");
    invite(owner, email());
    mvc.perform(
            delete("/api/members/" + userId(firstEmail))
                .cookie(session(owner))
                .header("Host", "localhost"))
        .andExpect(status().isConflict());
  }

  private String register(String name, String org) throws Exception {
    return register(email(), name, org);
  }

  private String register(String email, String name, String org) throws Exception {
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
    return cookie(result);
  }

  private String login(String email) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/login")
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"password-1\"}"))
            .andExpect(status().isOk())
            .andReturn();
    return cookie(result);
  }

  private String invite(String cookie, String email) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/invitations")
                    .cookie(session(cookie))
                    .header("Host", "localhost")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    return json(result, "id");
  }

  private void switchTo(String cookie, UUID orgId) throws Exception {
    mvc.perform(
            post("/api/session/organization")
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"organizationId\":\"" + orgId + "\"}"))
        .andExpect(status().isOk());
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

  private void assign(String cookie, String project, UUID userId, String role) throws Exception {
    mvc.perform(
            put("/api/projects/" + project + "/members/" + userId)
                .cookie(session(cookie))
                .header("Host", "localhost")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"" + role + "\"}"))
        .andExpect(status().isNoContent());
  }

  private String versionJson(String cookie, String project, String version) throws Exception {
    return mvc.perform(
            get("/api/projects/" + project + "/versions/" + version)
                .cookie(session(cookie))
                .header("Host", "localhost"))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private void install(String name, String table, String action) {
    jdbc.execute(
        """
        create or replace function %s() returns trigger
        language plpgsql as $$
        begin
          raise exception '%s failed';
        end $$
        """
            .formatted(name, name));
    jdbc.execute(
        "create trigger "
            + name
            + " before "
            + action
            + " on "
            + table
            + " for each row execute function "
            + name
            + "()");
  }

  private void drop(String name, String table) {
    jdbc.execute("drop trigger if exists " + name + " on " + table);
    jdbc.execute("drop function if exists " + name + "()");
  }

  private UUID orgIdOf(String sessionId) {
    return jdbc.queryForObject(
        "select org_id from session where id = ?::uuid", UUID.class, sessionId);
  }

  private UUID userId(String email) {
    return jdbc.queryForObject("select id from app_user where email = ?", UUID.class, email);
  }

  private String ownerEmail(String sessionId) {
    return jdbc.queryForObject(
        """
        select u.email from app_user u
        join session s on s.user_id = u.id
        where s.id = ?::uuid
        """,
        String.class,
        sessionId);
  }

  private String role(UUID orgId, String email) {
    return jdbc.queryForObject(
        """
        select m.role from org_membership m
        join app_user u on u.id = m.user_id
        where m.org_id = ? and u.email = ?
        """,
        String.class,
        orgId,
        email);
  }

  private int roleCount(UUID orgId, String email) {
    return count(
        """
        select count(*) from org_membership m
        join app_user u on u.id = m.user_id
        where m.org_id = ? and u.email = ?
        """,
        orgId,
        email);
  }

  private int projectRoles(UUID orgId, String email) {
    return count(
        """
        select count(*) from project_membership m
        join app_user u on u.id = m.user_id
        where m.org_id = ? and u.email = ?
        """,
        orgId,
        email);
  }

  private String projectRole(UUID orgId, String projectId, String email) {
    return jdbc.queryForObject(
        """
        select m.role from project_membership m
        join app_user u on u.id = m.user_id
        where m.org_id = ? and m.project_id = ?::uuid and u.email = ?
        """,
        String.class,
        orgId,
        projectId,
        email);
  }

  private int count(String sql, Object... args) {
    Integer count = jdbc.queryForObject(sql, Integer.class, args);
    return count == null ? 0 : count;
  }

  private static Cookie session(String id) {
    return new Cookie("fc_session", id);
  }

  private static String cookie(MvcResult result) {
    String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
    assertThat(header).isNotNull();
    return header.split(";", 2)[0].substring("fc_session=".length());
  }

  private static String email() {
    return "user-" + UUID.randomUUID() + "@example.com";
  }

  private static String host() {
    return "h" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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
