package faircopy.identity;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;

public final class Users {

  private final DSLContext dsl;
  private final PasswordHasher hasher;

  public Users(DSLContext dsl, PasswordHasher hasher) {
    this.dsl = dsl;
    this.hasher = hasher;
  }

  public UserId insert(DSLContext tx, String email, String password, String displayName) {
    UUID id = UUID.randomUUID();
    try {
      tx.insertInto(Columns.table("app_user"))
          .columns(
              Columns.uuid("id"),
              Columns.text("email"),
              Columns.text("password_hash"),
              Columns.text("display_name"))
          .values(id, email, hasher.hash(password), displayName)
          .execute();
    } catch (RuntimeException error) {
      throw SqlExceptions.uniqueOrRethrow(error, "这个邮箱已经注册");
    }
    return new UserId(id);
  }

  public Optional<AuthenticatedUser> verify(String email, String password) {
    var row =
        dsl.select(
                Columns.uuid("id"),
                Columns.text("email"),
                Columns.text("password_hash"),
                Columns.text("display_name"))
            .from(Columns.table("app_user"))
            .where(Columns.text("email").eq(email))
            .fetchOne();
    if (row == null) {
      return Optional.empty();
    }
    String hash = row.get(Columns.text("password_hash"));
    if (hash == null || !hasher.matches(password, hash)) {
      return Optional.empty();
    }
    return Optional.of(authenticated(row));
  }

  public Optional<AuthenticatedUser> findByEmail(DSLContext db, String email) {
    var row =
        db.select(Columns.uuid("id"), Columns.text("email"), Columns.text("display_name"))
            .from(Columns.table("app_user"))
            .where(Columns.text("email").eq(email))
            .fetchOne();
    if (row == null) {
      return Optional.empty();
    }
    return Optional.of(authenticated(row));
  }

  private static AuthenticatedUser authenticated(Record row) {
    return new AuthenticatedUser(
        new UserId(row.get(Columns.uuid("id"))),
        row.get(Columns.text("email")),
        row.get(Columns.text("display_name")));
  }
}
