package faircopy.content.draft;

import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jooq.DSLContext;

/** Markdown 里引用的附件必须属于同一组织。页面正文与导入的操作描述共用这一条规则。 */
public final class AttachmentReferences {

  private static final Pattern REFERENCE =
      Pattern.compile(
          "/api/attachments/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})");

  private AttachmentReferences() {}

  /** 只认规范地址 /api/attachments/{id}；其他组织或不存在的标识都按同一种无效处理。 调用方传入的 message 用于区分页面正文和操作描述。 */
  public static void requireInOrg(DSLContext tx, OrgId orgId, String markdown, String message) {
    if (markdown == null || markdown.isEmpty()) {
      return;
    }
    Matcher matcher = REFERENCE.matcher(markdown);
    while (matcher.find()) {
      UUID attachmentId = UUID.fromString(matcher.group(1));
      boolean exists =
          tx.fetchExists(
              tx.selectOne()
                  .from(Columns.table("attachment"))
                  .where(Columns.uuid("org_id").eq(orgId.value()))
                  .and(Columns.uuid("id").eq(attachmentId)));
      if (!exists) {
        throw DomainException.invalid(message);
      }
    }
  }
}
