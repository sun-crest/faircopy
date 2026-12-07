package faircopy.org;

import com.github.kagkarlsson.scheduler.task.helper.OneTimeTask;
import faircopy.identity.ActiveSession;
import faircopy.identity.AuthenticatedUser;
import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.Emails;
import faircopy.identity.Names;
import faircopy.identity.OrgId;
import faircopy.identity.Passwords;
import faircopy.identity.Sessions;
import faircopy.identity.SqlExceptions;
import faircopy.identity.UserId;
import faircopy.identity.Users;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;

/** 邀请、加入、转让、移除和项目角色各自一次提交。审计以后并进同一次提交，这一期不写 audit_event。 */
public final class Memberships {

  private static final Field<String> TASK_NAME = DSL.field(DSL.name("task_name"), String.class);
  private static final Field<String> TASK_INSTANCE =
      DSL.field(DSL.name("task_instance"), String.class);
  private static final Field<byte[]> TASK_DATA = DSL.field(DSL.name("task_data"), byte[].class);
  private static final Field<OffsetDateTime> EXECUTION_TIME =
      DSL.field(DSL.name("execution_time"), OffsetDateTime.class);
  private static final Field<Boolean> PICKED = DSL.field(DSL.name("picked"), Boolean.class);
  private static final Field<Long> VERSION = DSL.field(DSL.name("version"), Long.class);
  private static final Field<Short> PRIORITY = DSL.field(DSL.name("priority"), Short.class);

  private final DSLContext dsl;
  private final Users users;
  private final Sessions sessions;
  private final InvitationIdSerializer taskData = new InvitationIdSerializer();

  public Memberships(DSLContext dsl, Users users, Sessions sessions) {
    this.dsl = dsl;
    this.users = users;
    this.sessions = sessions;
  }

  public List<OrganizationSummary> organizations(UserId userId) {
    return dsl.select(
            Columns.uuid("organization", "id"),
            Columns.text("organization", "name"),
            Columns.text("org_membership", "role"))
        .from(Columns.table("org_membership"))
        .join(Columns.table("organization"))
        .on(Columns.uuid("organization", "id").eq(Columns.uuid("org_membership", "org_id")))
        .where(Columns.uuid("org_membership", "user_id").eq(userId.value()))
        .and(Columns.time("organization", "deleted_at").isNull())
        .and(Columns.time("organization", "banned_at").isNull())
        .orderBy(roleOrder().asc(), Columns.time("org_membership", "created_at").asc())
        .fetch(
            row ->
                new OrganizationSummary(
                    row.get(Columns.uuid("organization", "id")),
                    row.get(Columns.text("organization", "name")),
                    row.get(Columns.text("org_membership", "role"))));
  }

  public ActiveSession switchOrganization(UUID sessionId, OrgId target) {
    return dsl.transactionResult(
        configuration -> {
          DSLContext tx = configuration.dsl();
          UUID userUuid =
              tx.select(Columns.uuid("user_id"))
                  .from(Columns.table("session"))
                  .where(Columns.uuid("id").eq(sessionId))
                  .and(Columns.time("expires_at").gt(DSL.currentOffsetDateTime()))
                  .forUpdate()
                  .fetchOne(Columns.uuid("user_id"));
          if (userUuid == null) {
            throw DomainException.unauthorized();
          }
          UserId userId = new UserId(userUuid);
          Membership membership =
              membership(tx, target, userId).orElseThrow(DomainException::notFound);
          sessions.move(tx, sessionId, userId, target);
          return new ActiveSession(
              sessionId,
              userId,
              target,
              membership.email(),
              membership.displayName(),
              membership.organizationName(),
              membership.role());
        });
  }

  public List<MemberSummary> members(OrgId orgId, UserId actor) {
    if (orgRole(dsl, orgId, actor) == null) {
      throw DomainException.notFound();
    }
    return dsl.select(
            Columns.uuid("app_user", "id"),
            Columns.text("app_user", "email"),
            Columns.text("app_user", "display_name"),
            Columns.text("org_membership", "role"))
        .from(Columns.table("org_membership"))
        .join(Columns.table("app_user"))
        .on(Columns.uuid("app_user", "id").eq(Columns.uuid("org_membership", "user_id")))
        .where(Columns.uuid("org_membership", "org_id").eq(orgId.value()))
        .orderBy(roleOrder().asc(), Columns.text("app_user", "display_name").asc())
        .fetch(
            row ->
                new MemberSummary(
                    row.get(Columns.uuid("app_user", "id")),
                    row.get(Columns.text("app_user", "email")),
                    row.get(Columns.text("app_user", "display_name")),
                    row.get(Columns.text("org_membership", "role")),
                    null));
  }

  public List<MemberSummary> projectMembers(OrgId orgId, UserId actor, UUID projectId) {
    if (orgRole(dsl, orgId, actor) == null || !projectExists(dsl, orgId, projectId)) {
      throw DomainException.notFound();
    }
    return dsl.select(
            Columns.uuid("app_user", "id"),
            Columns.text("app_user", "email"),
            Columns.text("app_user", "display_name"),
            Columns.text("org_membership", "role"),
            Columns.text("project_membership", "role"))
        .from(Columns.table("org_membership"))
        .join(Columns.table("app_user"))
        .on(Columns.uuid("app_user", "id").eq(Columns.uuid("org_membership", "user_id")))
        .leftJoin(Columns.table("project_membership"))
        .on(
            Columns.uuid("project_membership", "org_id")
                .eq(Columns.uuid("org_membership", "org_id")))
        .and(
            Columns.uuid("project_membership", "user_id")
                .eq(Columns.uuid("org_membership", "user_id")))
        .and(Columns.uuid("project_membership", "project_id").eq(projectId))
        .where(Columns.uuid("org_membership", "org_id").eq(orgId.value()))
        .orderBy(roleOrder().asc(), Columns.text("app_user", "display_name").asc())
        .fetch(
            row ->
                new MemberSummary(
                    row.get(Columns.uuid("app_user", "id")),
                    row.get(Columns.text("app_user", "email")),
                    row.get(Columns.text("app_user", "display_name")),
                    row.get(Columns.text("org_membership", "role")),
                    row.get(Columns.text("project_membership", "role"))));
  }

  public InvitationResult invite(OrgId orgId, UserId actor, String emailRaw) {
    String email = Emails.normalize(emailRaw);
    return dsl.transactionResult(
        configuration -> {
          DSLContext tx = configuration.dsl();
          requireManager(tx, orgId, actor);
          if (memberByEmail(tx, orgId, email)) {
            throw DomainException.conflict("这个人已经是组织成员");
          }
          if (pendingInvitation(tx, orgId, email)) {
            throw DomainException.conflict("这个邮箱已经有待接受的邀请");
          }
          Optional<AuthenticatedUser> existing = users.findByEmail(tx, email);
          UUID invitationId = UUID.randomUUID();
          OffsetDateTime consumed =
              existing.isPresent() ? OffsetDateTime.now(ZoneOffset.UTC) : null;
          UUID existingUserId = existing.map(user -> user.id().value()).orElse(null);
          tx.insertInto(Columns.table("invitation"))
              .set(Columns.uuid("id"), invitationId)
              .set(Columns.uuid("org_id"), orgId.value())
              .set(Columns.text("email"), email)
              .set(Columns.uuid("invited_by_user_id"), actor.value())
              .set(Columns.uuid("existing_user_id"), existingUserId)
              .set(Columns.time("consumed_at"), consumed)
              .execute();
          if (existing.isPresent()) {
            try {
              tx.insertInto(Columns.table("org_membership"))
                  .columns(Columns.uuid("org_id"), Columns.uuid("user_id"), Columns.text("role"))
                  .values(orgId.value(), existing.get().id().value(), "member")
                  .execute();
            } catch (RuntimeException error) {
              throw SqlExceptions.uniqueOrRethrow(error, "这个人已经是组织成员");
            }
          }
          enqueue(tx, invitationId);
          return new InvitationResult(invitationId, email, existing.isPresent());
        });
  }

  public InvitationPreview preview(UUID invitationId) {
    var row =
        dsl.select(Columns.text("invitation", "email"), Columns.text("organization", "name"))
            .from(Columns.table("invitation"))
            .join(Columns.table("organization"))
            .on(Columns.uuid("organization", "id").eq(Columns.uuid("invitation", "org_id")))
            .where(Columns.uuid("invitation", "id").eq(invitationId))
            .and(Columns.time("invitation", "consumed_at").isNull())
            .and(Columns.time("organization", "deleted_at").isNull())
            .and(Columns.time("organization", "banned_at").isNull())
            .fetchOne();
    if (row == null) {
      throw DomainException.notFound();
    }
    return new InvitationPreview(
        invitationId,
        row.get(Columns.text("invitation", "email")),
        row.get(Columns.text("organization", "name")));
  }

  public ActiveSession acceptInvitation(
      UUID invitationId, String password, String displayNameRaw, Duration sessionTtl) {
    Passwords.require(password);
    String displayName = Names.required(displayNameRaw, "请填写显示名");
    return dsl.transactionResult(
        configuration -> {
          DSLContext tx = configuration.dsl();
          var invite =
              tx.select(Columns.uuid("org_id"), Columns.text("email"))
                  .from(Columns.table("invitation"))
                  .where(Columns.uuid("id").eq(invitationId))
                  .and(Columns.time("consumed_at").isNull())
                  .forUpdate()
                  .fetchOne();
          if (invite == null) {
            throw DomainException.notFound();
          }
          OrgId orgId = new OrgId(invite.get(Columns.uuid("org_id")));
          String email = invite.get(Columns.text("email"));
          String organizationName =
              tx.select(Columns.text("name"))
                  .from(Columns.table("organization"))
                  .where(Columns.uuid("id").eq(orgId.value()))
                  .and(Columns.time("deleted_at").isNull())
                  .and(Columns.time("banned_at").isNull())
                  .fetchOne(Columns.text("name"));
          if (organizationName == null) {
            throw DomainException.notFound();
          }
          UserId userId = users.insert(tx, email, password, displayName);
          try {
            tx.insertInto(Columns.table("org_membership"))
                .columns(Columns.uuid("org_id"), Columns.uuid("user_id"), Columns.text("role"))
                .values(orgId.value(), userId.value(), "member")
                .execute();
          } catch (RuntimeException error) {
            throw SqlExceptions.uniqueOrRethrow(error, "这个人已经是组织成员");
          }
          tx.update(Columns.table("invitation"))
              .set(Columns.time("consumed_at"), OffsetDateTime.now(ZoneOffset.UTC))
              .set(Columns.uuid("existing_user_id"), userId.value())
              .where(Columns.uuid("id").eq(invitationId))
              .and(Columns.uuid("org_id").eq(orgId.value()))
              .execute();
          UUID sessionId = sessions.insert(tx, userId, orgId, sessionTtl);
          return new ActiveSession(
              sessionId, userId, orgId, email, displayName, organizationName, "member");
        });
  }

  public void transferOwnership(OrgId orgId, UserId actor, UserId target) {
    if (actor.value().equals(target.value())) {
      throw DomainException.invalid("请选择另一位成员");
    }
    dsl.transaction(
        configuration -> {
          DSLContext tx = configuration.dsl();
          String actorRole = orgRole(tx, orgId, actor);
          if (actorRole == null) {
            throw DomainException.notFound();
          }
          if (!"owner".equals(actorRole)) {
            throw DomainException.forbidden();
          }
          String targetRole = orgRole(tx, orgId, target);
          if (targetRole == null) {
            throw DomainException.notFound();
          }
          int demoted =
              tx.update(Columns.table("org_membership"))
                  .set(Columns.text("role"), "org_admin")
                  .where(Columns.uuid("org_id").eq(orgId.value()))
                  .and(Columns.uuid("user_id").eq(actor.value()))
                  .and(Columns.text("role").eq("owner"))
                  .execute();
          if (demoted != 1) {
            throw DomainException.conflict("所有权已经变了");
          }
          int promoted =
              tx.update(Columns.table("org_membership"))
                  .set(Columns.text("role"), "owner")
                  .where(Columns.uuid("org_id").eq(orgId.value()))
                  .and(Columns.uuid("user_id").eq(target.value()))
                  .execute();
          if (promoted != 1) {
            throw DomainException.notFound();
          }
        });
  }

  public void remove(OrgId orgId, UserId actor, UserId target) {
    dsl.transaction(
        configuration -> {
          DSLContext tx = configuration.dsl();
          requireManager(tx, orgId, actor);
          String role = orgRole(tx, orgId, target);
          if (role == null) {
            throw DomainException.notFound();
          }
          if ("owner".equals(role)) {
            throw DomainException.conflict("不能移除拥有者");
          }
          tx.deleteFrom(Columns.table("project_membership"))
              .where(Columns.uuid("org_id").eq(orgId.value()))
              .and(Columns.uuid("user_id").eq(target.value()))
              .execute();
          int removed =
              tx.deleteFrom(Columns.table("org_membership"))
                  .where(Columns.uuid("org_id").eq(orgId.value()))
                  .and(Columns.uuid("user_id").eq(target.value()))
                  .execute();
          if (removed != 1) {
            throw DomainException.notFound();
          }
          sessions.deleteForMember(tx, orgId, target);
        });
  }

  public void assignProjectRole(
      OrgId orgId, UserId actor, UUID projectId, UserId target, String roleRaw) {
    String role = projectRole(roleRaw);
    dsl.transaction(
        configuration -> {
          DSLContext tx = configuration.dsl();
          requireProjectRoleManager(tx, orgId, projectId, actor);
          if (orgRole(tx, orgId, target) == null) {
            throw DomainException.notFound();
          }
          if ("reader".equals(role)) {
            tx.deleteFrom(Columns.table("project_membership"))
                .where(Columns.uuid("org_id").eq(orgId.value()))
                .and(Columns.uuid("project_id").eq(projectId))
                .and(Columns.uuid("user_id").eq(target.value()))
                .execute();
            return;
          }
          int updated =
              tx.update(Columns.table("project_membership"))
                  .set(Columns.text("role"), role)
                  .where(Columns.uuid("org_id").eq(orgId.value()))
                  .and(Columns.uuid("project_id").eq(projectId))
                  .and(Columns.uuid("user_id").eq(target.value()))
                  .execute();
          if (updated == 0) {
            tx.insertInto(Columns.table("project_membership"))
                .columns(
                    Columns.uuid("org_id"),
                    Columns.uuid("project_id"),
                    Columns.uuid("user_id"),
                    Columns.text("role"))
                .values(orgId.value(), projectId, target.value(), role)
                .execute();
          }
        });
  }

  private void enqueue(DSLContext tx, UUID invitationId) {
    tx.insertInto(Columns.table(InvitationWorkers.TABLE))
        .set(TASK_NAME, InvitationMailTasks.NAME)
        .set(TASK_INSTANCE, invitationId.toString())
        .set(TASK_DATA, taskData.serialize(invitationId))
        .set(EXECUTION_TIME, OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(5))
        .set(PICKED, false)
        .set(VERSION, 1L)
        .set(PRIORITY, (short) OneTimeTask.DEFAULT_PRIORITY)
        .execute();
  }

  private void requireManager(DSLContext tx, OrgId orgId, UserId actor) {
    String role = orgRole(tx, orgId, actor);
    if (role == null) {
      throw DomainException.notFound();
    }
    if (!"owner".equals(role) && !"org_admin".equals(role)) {
      throw DomainException.forbidden();
    }
  }

  private void requireProjectRoleManager(DSLContext tx, OrgId orgId, UUID projectId, UserId actor) {
    if (!projectExists(tx, orgId, projectId)) {
      throw DomainException.notFound();
    }
    String role = orgRole(tx, orgId, actor);
    if (role == null) {
      throw DomainException.notFound();
    }
    if ("owner".equals(role) || "org_admin".equals(role)) {
      return;
    }
    String projectRole = projectRole(tx, orgId, projectId, actor);
    if (!"project_admin".equals(projectRole)) {
      throw DomainException.forbidden();
    }
  }

  private static String projectRole(String raw) {
    if ("project_admin".equals(raw) || "editor".equals(raw) || "reader".equals(raw)) {
      return raw;
    }
    throw DomainException.invalid("角色只能是项目管理员、编辑者或内部读者");
  }

  private Optional<Membership> membership(DSLContext tx, OrgId orgId, UserId userId) {
    var row =
        tx.select(
                Columns.text("org_membership", "role"),
                Columns.text("organization", "name"),
                Columns.text("app_user", "email"),
                Columns.text("app_user", "display_name"))
            .from(Columns.table("org_membership"))
            .join(Columns.table("organization"))
            .on(Columns.uuid("organization", "id").eq(Columns.uuid("org_membership", "org_id")))
            .join(Columns.table("app_user"))
            .on(Columns.uuid("app_user", "id").eq(Columns.uuid("org_membership", "user_id")))
            .where(Columns.uuid("org_membership", "org_id").eq(orgId.value()))
            .and(Columns.uuid("org_membership", "user_id").eq(userId.value()))
            .and(Columns.time("organization", "deleted_at").isNull())
            .and(Columns.time("organization", "banned_at").isNull())
            .fetchOne();
    if (row == null) {
      return Optional.empty();
    }
    return Optional.of(
        new Membership(
            row.get(Columns.text("org_membership", "role")),
            row.get(Columns.text("organization", "name")),
            row.get(Columns.text("app_user", "email")),
            row.get(Columns.text("app_user", "display_name"))));
  }

  private String orgRole(DSLContext db, OrgId orgId, UserId userId) {
    return db.select(Columns.text("role"))
        .from(Columns.table("org_membership"))
        .where(Columns.uuid("org_id").eq(orgId.value()))
        .and(Columns.uuid("user_id").eq(userId.value()))
        .fetchOne(Columns.text("role"));
  }

  private String projectRole(DSLContext db, OrgId orgId, UUID projectId, UserId userId) {
    return db.select(Columns.text("role"))
        .from(Columns.table("project_membership"))
        .where(Columns.uuid("org_id").eq(orgId.value()))
        .and(Columns.uuid("project_id").eq(projectId))
        .and(Columns.uuid("user_id").eq(userId.value()))
        .fetchOne(Columns.text("role"));
  }

  private boolean projectExists(DSLContext db, OrgId orgId, UUID projectId) {
    return db.fetchExists(
        db.selectOne()
            .from(Columns.table("project"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("id").eq(projectId))
            .and(Columns.time("deleted_at").isNull()));
  }

  private boolean memberByEmail(DSLContext tx, OrgId orgId, String email) {
    return tx.fetchExists(
        tx.selectOne()
            .from(Columns.table("org_membership"))
            .join(Columns.table("app_user"))
            .on(Columns.uuid("app_user", "id").eq(Columns.uuid("org_membership", "user_id")))
            .where(Columns.uuid("org_membership", "org_id").eq(orgId.value()))
            .and(Columns.text("app_user", "email").eq(email)));
  }

  private boolean pendingInvitation(DSLContext tx, OrgId orgId, String email) {
    return tx.fetchExists(
        tx.selectOne()
            .from(Columns.table("invitation"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.text("email").eq(email))
            .and(Columns.time("consumed_at").isNull()));
  }

  private static Field<Integer> roleOrder() {
    return DSL.when(Columns.text("org_membership", "role").eq("owner"), 0)
        .when(Columns.text("org_membership", "role").eq("org_admin"), 1)
        .otherwise(2);
  }

  private record Membership(
      String role, String organizationName, String email, String displayName) {}
}
