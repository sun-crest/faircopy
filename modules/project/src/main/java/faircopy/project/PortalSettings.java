package faircopy.project;

import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.Names;
import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jooq.DSLContext;

/** 门户外观。只有项目管理员能改，只写 project_portal，不改主机标签。 */
public final class PortalSettings {

  private static final Pattern COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");

  private final DSLContext dsl;
  private final ProjectAccess access;

  public PortalSettings(DSLContext dsl, ProjectAccess access) {
    this.dsl = dsl;
    this.access = access;
  }

  public PortalConfig update(
      OrgId orgId,
      UserId actor,
      UUID projectId,
      String displayNameRaw,
      UUID logoAttachmentId,
      String primaryColorRaw) {
    access.requireAdmin(orgId, projectId, actor);
    String displayName = Names.required(displayNameRaw, "请填写项目名称", "项目名称最长 80 个字符");
    String primaryColor = primaryColor(primaryColorRaw);
    if (logoAttachmentId != null && !attachmentInOrg(orgId, logoAttachmentId)) {
      throw DomainException.invalid("Logo 必须属于同一组织");
    }
    int updated =
        dsl.update(Columns.table("project_portal"))
            .set(Columns.text("display_name"), displayName)
            .set(Columns.uuid("logo_attachment_id"), logoAttachmentId)
            .set(Columns.text("primary_color"), primaryColor)
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("project_id").eq(projectId))
            .execute();
    if (updated != 1) {
      throw DomainException.notFound();
    }
    return new PortalConfig(displayName, logoAttachmentId, primaryColor);
  }

  private boolean attachmentInOrg(OrgId orgId, UUID attachmentId) {
    return dsl.fetchExists(
        dsl.selectOne()
            .from(Columns.table("attachment"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("id").eq(attachmentId)));
  }

  private static String primaryColor(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String color = raw.trim();
    if (!COLOR.matcher(color).matches()) {
      throw DomainException.invalid("主色必须是 #RRGGBB");
    }
    return color.toLowerCase(Locale.ROOT);
  }

  public record PortalConfig(String displayName, UUID logoAttachmentId, String primaryColor) {}
}
