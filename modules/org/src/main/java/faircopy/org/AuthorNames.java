package faircopy.org;

import faircopy.identity.Columns;
import faircopy.identity.OrgId;
import java.util.UUID;
import org.jooq.DSLContext;

/** 作者显示名在读取时决定。仍是组织成员就用显示名，否则是已移除成员。 */
public final class AuthorNames {

  public static final String REMOVED = "已移除成员";

  private AuthorNames() {}

  public static String ofMember(DSLContext db, OrgId orgId, UUID userId) {
    String name =
        db.select(Columns.text("app_user", "display_name"))
            .from(Columns.table("org_membership"))
            .join(Columns.table("app_user"))
            .on(Columns.uuid("app_user", "id").eq(Columns.uuid("org_membership", "user_id")))
            .where(Columns.uuid("org_membership", "org_id").eq(orgId.value()))
            .and(Columns.uuid("org_membership", "user_id").eq(userId))
            .fetchOne(Columns.text("app_user", "display_name"));
    return choose(name == null ? null : userId, name);
  }

  public static String choose(UUID membershipUserId, String displayName) {
    if (membershipUserId == null || displayName == null || displayName.isBlank()) {
      return REMOVED;
    }
    return displayName;
  }
}
