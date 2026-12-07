package faircopy.identity;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

public final class Sessions {

  private final DSLContext dsl;

  public Sessions(DSLContext dsl) {
    this.dsl = dsl;
  }

  public UUID insert(DSLContext tx, UserId userId, OrgId orgId, Duration ttl) {
    UUID id = UUID.randomUUID();
    OffsetDateTime expires = OffsetDateTime.now(ZoneOffset.UTC).plus(ttl);
    tx.insertInto(Columns.table("session"))
        .columns(
            Columns.uuid("id"),
            Columns.uuid("user_id"),
            Columns.uuid("org_id"),
            Columns.time("expires_at"))
        .values(id, userId.value(), orgId.value(), expires)
        .execute();
    return id;
  }

  public Optional<ActiveSession> find(UUID sessionId) {
    var row =
        dsl.select(
                Columns.uuid("session", "id"),
                Columns.uuid("session", "user_id"),
                Columns.uuid("session", "org_id"),
                Columns.text("app_user", "email"),
                Columns.text("app_user", "display_name"),
                Columns.text("organization", "name"),
                Columns.text("org_membership", "role"))
            .from(Columns.table("session"))
            .join(Columns.table("app_user"))
            .on(Columns.uuid("app_user", "id").eq(Columns.uuid("session", "user_id")))
            .join(Columns.table("organization"))
            .on(Columns.uuid("organization", "id").eq(Columns.uuid("session", "org_id")))
            .join(Columns.table("org_membership"))
            .on(Columns.uuid("org_membership", "org_id").eq(Columns.uuid("session", "org_id")))
            .and(Columns.uuid("org_membership", "user_id").eq(Columns.uuid("session", "user_id")))
            .where(Columns.uuid("session", "id").eq(sessionId))
            .and(Columns.time("session", "expires_at").gt(DSL.currentOffsetDateTime()))
            .and(Columns.time("organization", "deleted_at").isNull())
            .and(Columns.time("organization", "banned_at").isNull())
            .fetchOne();
    if (row == null) {
      return Optional.empty();
    }
    return Optional.of(
        new ActiveSession(
            row.get(Columns.uuid("session", "id")),
            new UserId(row.get(Columns.uuid("session", "user_id"))),
            new OrgId(row.get(Columns.uuid("session", "org_id"))),
            row.get(Columns.text("app_user", "email")),
            row.get(Columns.text("app_user", "display_name")),
            row.get(Columns.text("organization", "name")),
            row.get(Columns.text("org_membership", "role"))));
  }

  public void delete(UUID sessionId) {
    dsl.deleteFrom(Columns.table("session")).where(Columns.uuid("id").eq(sessionId)).execute();
  }

  public void deleteForMember(DSLContext tx, OrgId orgId, UserId userId) {
    tx.deleteFrom(Columns.table("session"))
        .where(Columns.uuid("org_id").eq(orgId.value()))
        .and(Columns.uuid("user_id").eq(userId.value()))
        .execute();
  }

  public void move(DSLContext tx, UUID sessionId, UserId userId, OrgId orgId) {
    int updated =
        tx.update(Columns.table("session"))
            .set(Columns.uuid("org_id"), orgId.value())
            .where(Columns.uuid("id").eq(sessionId))
            .and(Columns.uuid("user_id").eq(userId.value()))
            .execute();
    if (updated != 1) {
      throw DomainException.unauthorized();
    }
  }
}
