package faircopy.server;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@ActiveProfiles("api")
@Testcontainers
class ApiSchemaTest {

  @Container
  static PostgreSQLContainer postgres =
      new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"));

  @DynamicPropertySource
  static void datasource(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", postgres::getJdbcUrl);
    registry.add("spring.datasource.username", postgres::getUsername);
    registry.add("spring.datasource.password", postgres::getPassword);
  }

  @Autowired JdbcTemplate jdbc;

  @Test
  void migratesTheAcceptedTables() {
    assertThat(currentVersion()).isEqualTo(SchemaVersion.LATEST);
    assertThat(tablesWithOrgId()).containsExactlyInAnyOrderElementsOf(tenantTables());
    assertThat(tablesWithoutOrgId()).containsAll(platformTables());
    assertThat(columnNames("node")).contains("visibility").doesNotContain("status");
    assertThat(columnNames("spec")).contains("draft_document", "published_document");
    assertThat(columnNames("operation_draft")).contains("detail_json");
    assertThat(columnNames("operation_snapshot")).contains("detail_json");
    assertThat(tableExists("node_draft")).isTrue();
    assertThat(tableExists("node_snapshot")).isTrue();
  }

  private String currentVersion() {
    return jdbc.queryForObject(
        """
        select version from flyway_schema_history
        where success
        order by installed_rank desc
        limit 1
        """,
        String.class);
  }

  private Set<String> tablesWithOrgId() {
    return Set.copyOf(
        jdbc.query(
            """
            select table_name
            from information_schema.columns
            where table_schema = 'public'
              and column_name = 'org_id'
              and is_nullable = 'NO'
            """,
            (row, index) -> row.getString(1)));
  }

  private Set<String> tablesWithoutOrgId() {
    return Set.copyOf(
        jdbc.query(
            """
            select table_name
            from information_schema.tables
            where table_schema = 'public'
              and table_type = 'BASE TABLE'
              and table_name not in (
                select table_name
                from information_schema.columns
                where table_schema = 'public' and column_name = 'org_id'
              )
            """,
            (row, index) -> row.getString(1)));
  }

  private Set<String> columnNames(String table) {
    return Set.copyOf(
        jdbc.query(
            """
            select column_name
            from information_schema.columns
            where table_schema = 'public' and table_name = ?
            """,
            (row, index) -> row.getString(1),
            table));
  }

  private boolean tableExists(String table) {
    Integer count =
        jdbc.queryForObject(
            """
            select count(*)
            from information_schema.tables
            where table_schema = 'public' and table_name = ?
            """,
            Integer.class,
            table);
    return count != null && count == 1;
  }

  private static Set<String> tenantTables() {
    return Set.of(
        "session",
        "org_membership",
        "invitation",
        "project",
        "product_version",
        "project_membership",
        "attachment",
        "project_portal",
        "spec",
        "node",
        "node_draft",
        "node_snapshot",
        "operation_draft",
        "operation_snapshot",
        "audit_event");
  }

  private static Set<String> platformTables() {
    return Set.of(
        "app_user",
        "operator_account",
        "operator_session",
        "organization",
        "scheduled_tasks",
        "flyway_schema_history");
  }
}
