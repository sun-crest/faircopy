package faircopy.org;

import faircopy.identity.ActiveSession;
import faircopy.identity.AuthenticatedUser;
import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.Emails;
import faircopy.identity.IdentityProvider;
import faircopy.identity.Names;
import faircopy.identity.OrgId;
import faircopy.identity.Passwords;
import faircopy.identity.Sessions;
import faircopy.identity.UserId;
import faircopy.identity.Users;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** 注册并建立组织：用户、组织、拥有者成员和该组织的会话同一次提交。 */
public final class Accounts {

  private final DSLContext dsl;
  private final Users users;
  private final Sessions sessions;
  private final IdentityProvider identities;

  public Accounts(DSLContext dsl, Users users, Sessions sessions, IdentityProvider identities) {
    this.dsl = dsl;
    this.users = users;
    this.sessions = sessions;
    this.identities = identities;
  }

  public ActiveSession register(
      String emailRaw,
      String password,
      String displayNameRaw,
      String organizationNameRaw,
      Duration sessionTtl) {
    String email = Emails.normalize(emailRaw);
    Passwords.require(password);
    String displayName = Names.required(displayNameRaw, "请填写显示名");
    String organizationName = Names.required(organizationNameRaw, "请填写组织名称");
    return dsl.transactionResult(
        configuration -> {
          DSLContext tx = configuration.dsl();
          UserId userId = users.insert(tx, email, password, displayName);
          UUID orgUuid = UUID.randomUUID();
          tx.insertInto(Columns.table("organization"))
              .columns(Columns.uuid("id"), Columns.text("name"))
              .values(orgUuid, organizationName)
              .execute();
          tx.insertInto(Columns.table("org_membership"))
              .columns(Columns.uuid("org_id"), Columns.uuid("user_id"), Columns.text("role"))
              .values(orgUuid, userId.value(), "owner")
              .execute();
          OrgId orgId = new OrgId(orgUuid);
          UUID sessionId = sessions.insert(tx, userId, orgId, sessionTtl);
          return new ActiveSession(
              sessionId, userId, orgId, email, displayName, organizationName, "owner");
        });
  }

  public ActiveSession login(String emailRaw, String password, Duration sessionTtl) {
    String email = Emails.normalize(emailRaw);
    Passwords.require(password);
    AuthenticatedUser user =
        identities.authenticate(email, password).orElseThrow(DomainException::unauthorized);
    return dsl.transactionResult(
        configuration -> {
          DSLContext tx = configuration.dsl();
          Membership membership =
              membership(tx, user.id()).orElseThrow(DomainException::unauthorized);
          UUID sessionId = sessions.insert(tx, user.id(), membership.orgId(), sessionTtl);
          return new ActiveSession(
              sessionId,
              user.id(),
              membership.orgId(),
              user.email(),
              user.displayName(),
              membership.organizationName(),
              membership.role());
        });
  }

  public Optional<ActiveSession> session(UUID sessionId) {
    return sessions.find(sessionId);
  }

  public void logout(UUID sessionId) {
    sessions.delete(sessionId);
  }

  private Optional<Membership> membership(DSLContext tx, UserId userId) {
    var row =
        tx.select(
                Columns.uuid("org_membership", "org_id"),
                Columns.text("org_membership", "role"),
                Columns.text("organization", "name"))
            .from(Columns.table("org_membership"))
            .join(Columns.table("organization"))
            .on(Columns.uuid("organization", "id").eq(Columns.uuid("org_membership", "org_id")))
            .where(Columns.uuid("org_membership", "user_id").eq(userId.value()))
            .and(Columns.time("organization", "deleted_at").isNull())
            .and(Columns.time("organization", "banned_at").isNull())
            .orderBy(
                org.jooq
                    .impl
                    .DSL
                    .when(Columns.text("org_membership", "role").eq("owner"), 0)
                    .when(Columns.text("org_membership", "role").eq("org_admin"), 1)
                    .otherwise(2)
                    .asc(),
                Columns.time("org_membership", "created_at").asc())
            .limit(1)
            .fetchOne();
    if (row == null) {
      return Optional.empty();
    }
    return Optional.of(
        new Membership(
            new OrgId(row.get(Columns.uuid("org_membership", "org_id"))),
            row.get(Columns.text("org_membership", "role")),
            row.get(Columns.text("organization", "name"))));
  }

  private record Membership(OrgId orgId, String role, String organizationName) {}
}
