package faircopy.project;

import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

public final class ProjectAccess {

  private final DSLContext dsl;

  public ProjectAccess(DSLContext dsl) {
    this.dsl = dsl;
  }

  public Optional<String> orgRole(OrgId orgId, UserId userId) {
    String role =
        dsl.select(Columns.text("role"))
            .from(Columns.table("org_membership"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("user_id").eq(userId.value()))
            .fetchOne(Columns.text("role"));
    return Optional.ofNullable(role);
  }

  public boolean projectExists(OrgId orgId, UUID projectId) {
    return dsl.fetchExists(
        dsl.selectOne()
            .from(Columns.table("project"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("id").eq(projectId))
            .and(Columns.time("deleted_at").isNull()));
  }

  public Optional<String> projectRole(OrgId orgId, UUID projectId, UserId userId) {
    String role =
        dsl.select(Columns.text("role"))
            .from(Columns.table("project_membership"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("project_id").eq(projectId))
            .and(Columns.uuid("user_id").eq(userId.value()))
            .fetchOne(Columns.text("role"));
    return Optional.ofNullable(role);
  }

  public boolean isWriter(OrgId orgId, UUID projectId, UserId userId) {
    return projectRole(orgId, projectId, userId)
        .filter(role -> "project_admin".equals(role) || "editor".equals(role))
        .isPresent();
  }

  /** 组织内任一项目的写权限。附件读取用它判断能否看本组织全部附件。 */
  public boolean isWriterInAnyProject(OrgId orgId, UserId userId) {
    return dsl.fetchExists(
        dsl.selectOne()
            .from(Columns.table("project_membership"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("user_id").eq(userId.value()))
            .and(Columns.text("role").in("project_admin", "editor")));
  }

  public void requireMember(OrgId orgId, UserId userId) {
    if (orgRole(orgId, userId).isEmpty()) {
      throw DomainException.notFound();
    }
  }

  public void requireManager(OrgId orgId, UserId userId) {
    String role = orgRole(orgId, userId).orElseThrow(DomainException::notFound);
    if (!"owner".equals(role) && !"org_admin".equals(role)) {
      throw DomainException.forbidden();
    }
  }

  public void requireWriter(OrgId orgId, UUID projectId, UserId userId) {
    if (!projectExists(orgId, projectId)) {
      throw DomainException.notFound();
    }
    if (!isWriter(orgId, projectId, userId)) {
      throw DomainException.forbidden();
    }
  }

  public void requireAdmin(OrgId orgId, UUID projectId, UserId userId) {
    if (!projectExists(orgId, projectId)) {
      throw DomainException.notFound();
    }
    String role = projectRole(orgId, projectId, userId).orElse(null);
    if (!"project_admin".equals(role)) {
      throw DomainException.forbidden();
    }
  }
}
