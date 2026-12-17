package faircopy.project;

import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.Names;
import faircopy.identity.OrgId;
import faircopy.identity.SqlExceptions;
import faircopy.identity.UserId;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jooq.DSLContext;

/** 项目、不可改的主机标签、产品版本和 latest。发布不改 latest。 */
public final class Projects {

  private static final Pattern VERSION_LABEL = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,39}$");

  private final DSLContext dsl;
  private final ProjectAccess access;

  public Projects(DSLContext dsl, ProjectAccess access) {
    this.dsl = dsl;
    this.access = access;
  }

  public ProjectSummary create(OrgId orgId, UserId actor, String nameRaw, String hostLabelRaw) {
    access.requireManager(orgId, actor);
    String name = Names.required(nameRaw, "请填写项目名称");
    String hostLabel = HostLabels.normalize(hostLabelRaw);
    return dsl.transactionResult(
        configuration -> {
          DSLContext tx = configuration.dsl();
          UUID projectId = UUID.randomUUID();
          try {
            tx.insertInto(Columns.table("project"))
                .columns(
                    Columns.uuid("id"),
                    Columns.uuid("org_id"),
                    Columns.text("host_label"),
                    Columns.text("nav_policy"))
                .values(projectId, orgId.value(), hostLabel, "by_tag")
                .execute();
          } catch (RuntimeException error) {
            throw SqlExceptions.uniqueOrRethrow(error, "这个主机标签已经有人使用");
          }
          tx.insertInto(Columns.table("project_portal"))
              .columns(
                  Columns.uuid("project_id"), Columns.uuid("org_id"), Columns.text("display_name"))
              .values(projectId, orgId.value(), name)
              .execute();
          tx.insertInto(Columns.table("project_membership"))
              .columns(
                  Columns.uuid("org_id"),
                  Columns.uuid("project_id"),
                  Columns.uuid("user_id"),
                  Columns.text("role"))
              .values(orgId.value(), projectId, actor.value(), "project_admin")
              .execute();
          return new ProjectSummary(projectId, name, hostLabel, "project_admin", null);
        });
  }

  public List<ProjectSummary> list(OrgId orgId, UserId actor) {
    access.requireMember(orgId, actor);
    return dsl.select(
            Columns.uuid("project", "id"),
            Columns.text("project_portal", "display_name"),
            Columns.text("project", "host_label"),
            Columns.text("project_membership", "role"),
            Columns.text("product_version", "label"))
        .from(Columns.table("project"))
        .join(Columns.table("project_portal"))
        .on(Columns.uuid("project_portal", "project_id").eq(Columns.uuid("project", "id")))
        .and(Columns.uuid("project_portal", "org_id").eq(Columns.uuid("project", "org_id")))
        .leftJoin(Columns.table("project_membership"))
        .on(Columns.uuid("project_membership", "project_id").eq(Columns.uuid("project", "id")))
        .and(Columns.uuid("project_membership", "org_id").eq(Columns.uuid("project", "org_id")))
        .and(Columns.uuid("project_membership", "user_id").eq(actor.value()))
        .leftJoin(Columns.table("product_version"))
        .on(Columns.uuid("product_version", "id").eq(Columns.uuid("project", "latest_version_id")))
        .and(Columns.uuid("product_version", "org_id").eq(Columns.uuid("project", "org_id")))
        .where(Columns.uuid("project", "org_id").eq(orgId.value()))
        .and(Columns.time("project", "deleted_at").isNull())
        .orderBy(Columns.time("project", "created_at").asc())
        .fetch(
            row ->
                new ProjectSummary(
                    row.get(Columns.uuid("project", "id")),
                    row.get(Columns.text("project_portal", "display_name")),
                    row.get(Columns.text("project", "host_label")),
                    row.get(Columns.text("project_membership", "role")),
                    row.get(Columns.text("product_version", "label"))));
  }

  public ProjectDetail get(OrgId orgId, UserId actor, UUID projectId) {
    access.requireMember(orgId, actor);
    var row =
        dsl.select(
                Columns.uuid("project", "id"),
                Columns.text("project_portal", "display_name"),
                Columns.text("project", "host_label"),
                Columns.text("project_membership", "role"),
                Columns.text("project_portal", "primary_color"),
                Columns.uuid("project_portal", "logo_attachment_id"))
            .from(Columns.table("project"))
            .join(Columns.table("project_portal"))
            .on(Columns.uuid("project_portal", "project_id").eq(Columns.uuid("project", "id")))
            .and(Columns.uuid("project_portal", "org_id").eq(Columns.uuid("project", "org_id")))
            .leftJoin(Columns.table("project_membership"))
            .on(Columns.uuid("project_membership", "project_id").eq(Columns.uuid("project", "id")))
            .and(Columns.uuid("project_membership", "org_id").eq(Columns.uuid("project", "org_id")))
            .and(Columns.uuid("project_membership", "user_id").eq(actor.value()))
            .where(Columns.uuid("project", "org_id").eq(orgId.value()))
            .and(Columns.uuid("project", "id").eq(projectId))
            .and(Columns.time("project", "deleted_at").isNull())
            .fetchOne();
    if (row == null) {
      throw DomainException.notFound();
    }
    String role = row.get(Columns.text("project_membership", "role"));
    boolean writer = "project_admin".equals(role) || "editor".equals(role);
    return new ProjectDetail(
        row.get(Columns.uuid("project", "id")),
        row.get(Columns.text("project_portal", "display_name")),
        row.get(Columns.text("project", "host_label")),
        role,
        row.get(Columns.text("project_portal", "primary_color")),
        row.get(Columns.uuid("project_portal", "logo_attachment_id")),
        versions(orgId, projectId, !writer));
  }

  public VersionState addVersion(OrgId orgId, UserId actor, UUID projectId, String labelRaw) {
    access.requireAdmin(orgId, projectId, actor);
    String label = versionLabel(labelRaw);
    UUID versionId = UUID.randomUUID();
    try {
      dsl.insertInto(Columns.table("product_version"))
          .columns(
              Columns.uuid("id"),
              Columns.uuid("org_id"),
              Columns.uuid("project_id"),
              Columns.text("label"))
          .values(versionId, orgId.value(), projectId, label)
          .execute();
    } catch (RuntimeException error) {
      throw SqlExceptions.uniqueOrRethrow(error, "这个版本标签已经存在");
    }
    return new VersionState(versionId, label, false, null, false);
  }

  public void setLatest(OrgId orgId, UserId actor, UUID projectId, UUID versionId) {
    access.requireAdmin(orgId, projectId, actor);
    dsl.transaction(
        configuration -> {
          DSLContext tx = configuration.dsl();
          boolean published =
              tx.fetchExists(
                  tx.selectOne()
                      .from(Columns.table("product_version"))
                      .where(Columns.uuid("org_id").eq(orgId.value()))
                      .and(Columns.uuid("project_id").eq(projectId))
                      .and(Columns.uuid("id").eq(versionId))
                      .and(Columns.time("published_at").isNotNull()));
          if (!published) {
            boolean exists =
                tx.fetchExists(
                    tx.selectOne()
                        .from(Columns.table("product_version"))
                        .where(Columns.uuid("org_id").eq(orgId.value()))
                        .and(Columns.uuid("project_id").eq(projectId))
                        .and(Columns.uuid("id").eq(versionId)));
            if (!exists) {
              throw DomainException.notFound();
            }
            throw DomainException.invalid("只能把已经发布过的版本设为 latest");
          }
          tx.update(Columns.table("project"))
              .set(Columns.uuid("latest_version_id"), versionId)
              .where(Columns.uuid("org_id").eq(orgId.value()))
              .and(Columns.uuid("id").eq(projectId))
              .execute();
        });
  }

  /** 只改导航结构策略这一列，不重写已有草稿；下一次导入才按新策略生成分组。 */
  public void updateNavPolicy(OrgId orgId, UserId actor, UUID projectId, String policy) {
    access.requireAdmin(orgId, projectId, actor);
    if (!"by_tag".equals(policy) && !"whole_spec".equals(policy)) {
      throw DomainException.invalid("导航结构只能按 tag，或整份规格一组");
    }
    int updated =
        dsl.update(Columns.table("project"))
            .set(Columns.text("nav_policy"), policy)
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("id").eq(projectId))
            .execute();
    if (updated != 1) {
      throw DomainException.notFound();
    }
  }

  public Optional<VersionState> findVersion(OrgId orgId, UUID projectId, UUID versionId) {
    return versions(orgId, projectId, false).stream()
        .filter(version -> version.id().equals(versionId))
        .findFirst();
  }

  public boolean versionExists(DSLContext tx, OrgId orgId, UUID projectId, UUID versionId) {
    return tx.fetchExists(
        tx.selectOne()
            .from(Columns.table("product_version"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("project_id").eq(projectId))
            .and(Columns.uuid("id").eq(versionId)));
  }

  private List<VersionState> versions(OrgId orgId, UUID projectId, boolean publishedOnly) {
    var query =
        dsl.select(
                Columns.uuid("product_version", "id"),
                Columns.text("product_version", "label"),
                Columns.time("product_version", "published_at"),
                Columns.uuid("project", "latest_version_id"))
            .from(Columns.table("product_version"))
            .join(Columns.table("project"))
            .on(Columns.uuid("project", "id").eq(Columns.uuid("product_version", "project_id")))
            .and(Columns.uuid("project", "org_id").eq(Columns.uuid("product_version", "org_id")))
            .where(Columns.uuid("product_version", "org_id").eq(orgId.value()))
            .and(Columns.uuid("product_version", "project_id").eq(projectId));
    if (publishedOnly) {
      query = query.and(Columns.time("product_version", "published_at").isNotNull());
    }
    return query
        .orderBy(Columns.time("product_version", "created_at").asc())
        .fetch(
            row -> {
              UUID id = row.get(Columns.uuid("product_version", "id"));
              OffsetDateTime publishedAt = row.get(Columns.time("product_version", "published_at"));
              UUID latest = row.get(Columns.uuid("project", "latest_version_id"));
              return new VersionState(
                  id,
                  row.get(Columns.text("product_version", "label")),
                  publishedAt != null,
                  publishedAt,
                  id.equals(latest));
            });
  }

  private static String versionLabel(String raw) {
    if (raw == null || raw.isBlank()) {
      throw DomainException.invalid("请填写版本标签");
    }
    String label = raw.trim();
    if (!VERSION_LABEL.matcher(label).matches()) {
      throw DomainException.invalid("版本标签只能使用字母、数字、点、下划线和连字符");
    }
    return label;
  }
}
