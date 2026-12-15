package faircopy.attachment;

import faircopy.content.published.PublishedAttachments;
import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import java.io.InputStream;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;

/** 附件元数据与按组织隔离的读取授权。对象键带组织标识，桶不公开，字节只经 API 读出。 上传先写对象再写元数据；元数据失败时删除刚写入的对象。数据库行是对象存在的依据。 */
public final class Attachments {

  private final DSLContext dsl;
  private final ProjectAccessCheck access;
  private final PublishedAttachments published;
  private final AttachmentStore store;
  private final long maxBytes;

  public Attachments(
      DSLContext dsl,
      ProjectAccessCheck access,
      PublishedAttachments published,
      AttachmentStore store,
      long maxBytes) {
    this.dsl = dsl;
    this.access = access;
    this.published = published;
    this.store = store;
    this.maxBytes = maxBytes;
  }

  public Attachment upload(
      OrgId orgId,
      UserId actor,
      UUID projectId,
      String filenameRaw,
      String contentTypeRaw,
      byte[] content) {
    if (!access.projectExists(orgId, projectId)) {
      throw DomainException.notFound();
    }
    if (!access.isWriter(orgId, projectId, actor)) {
      throw DomainException.forbidden();
    }
    if (content == null || content.length == 0) {
      throw DomainException.invalid("文件为空");
    }
    if (content.length > maxBytes) {
      throw DomainException.invalid("附件太大，单次上传上限为 " + maxBytes + " 字节");
    }
    String filename = Filenames.safe(filenameRaw);
    String contentType = ContentTypes.safe(contentTypeRaw);
    UUID id = UUID.randomUUID();
    String objectKey = objectKey(orgId, id);
    store.put(objectKey, content, contentType);
    try {
      dsl.insertInto(Columns.table("attachment"))
          .columns(
              Columns.uuid("id"),
              Columns.uuid("org_id"),
              Columns.text("object_key"),
              Columns.text("filename"),
              Columns.text("content_type"),
              org.jooq.impl.DSL.field("byte_size", Long.class),
              Columns.uuid("created_by"))
          .values(
              id,
              orgId.value(),
              objectKey,
              filename,
              contentType,
              (long) content.length,
              actor.value())
          .execute();
    } catch (RuntimeException error) {
      store.delete(objectKey);
      throw error;
    }
    return new Attachment(id, canonicalUrl(id), filename, contentType, content.length);
  }

  /** 工作区主机：需要组织成员。写权限读者可读本组织全部附件，普通内部读者只读被引用或作 Logo 的附件。 */
  public AttachmentContent openForWorkspace(OrgId orgId, UserId actor, UUID attachmentId) {
    if (!isMember(orgId, actor)) {
      throw DomainException.notFound();
    }
    Row row = find(orgId, attachmentId);
    if (row == null) {
      throw DomainException.notFound();
    }
    if (!access.isWriterInAnyProject(orgId, actor)
        && !logoInOrg(orgId, attachmentId)
        && !published.referencedInAnySnapshot(orgId, canonicalUrl(attachmentId))) {
      throw DomainException.notFound();
    }
    return open(row);
  }

  /** 门户主机：组织与项目来自主机解析。只认本项目 Logo 或本项目公开快照里的引用。 */
  public AttachmentContent openForPortal(OrgId orgId, UUID projectId, UUID attachmentId) {
    Row row = find(orgId, attachmentId);
    if (row == null) {
      throw DomainException.notFound();
    }
    if (!logoOfProject(orgId, projectId, attachmentId)
        && !published.referencedInPublicSnapshot(orgId, projectId, canonicalUrl(attachmentId))) {
      throw DomainException.notFound();
    }
    return open(row);
  }

  private AttachmentContent open(Row row) {
    InputStream stream = store.open(row.objectKey()).orElseThrow(DomainException::notFound);
    return new AttachmentContent(row.filename(), row.contentType(), row.byteSize(), stream);
  }

  private Row find(OrgId orgId, UUID attachmentId) {
    Record row =
        dsl.select(
                Columns.text("object_key"),
                Columns.text("filename"),
                Columns.text("content_type"),
                org.jooq.impl.DSL.field("byte_size", Long.class))
            .from(Columns.table("attachment"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("id").eq(attachmentId))
            .fetchOne();
    if (row == null) {
      return null;
    }
    return new Row(
        row.get(Columns.text("object_key")),
        row.get(Columns.text("filename")),
        row.get(Columns.text("content_type")),
        row.get(org.jooq.impl.DSL.field("byte_size", Long.class)));
  }

  private boolean isMember(OrgId orgId, UserId actor) {
    return dsl.fetchExists(
        dsl.selectOne()
            .from(Columns.table("org_membership"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("user_id").eq(actor.value())));
  }

  private boolean logoInOrg(OrgId orgId, UUID attachmentId) {
    return dsl.fetchExists(
        dsl.selectOne()
            .from(Columns.table("project_portal"))
            .join(Columns.table("project"))
            .on(Columns.uuid("project", "id").eq(Columns.uuid("project_portal", "project_id")))
            .and(Columns.uuid("project", "org_id").eq(Columns.uuid("project_portal", "org_id")))
            .where(Columns.uuid("project", "org_id").eq(orgId.value()))
            .and(Columns.uuid("project_portal", "logo_attachment_id").eq(attachmentId))
            .and(Columns.time("project", "deleted_at").isNull()));
  }

  private boolean logoOfProject(OrgId orgId, UUID projectId, UUID attachmentId) {
    return dsl.fetchExists(
        dsl.selectOne()
            .from(Columns.table("project_portal"))
            .join(Columns.table("project"))
            .on(Columns.uuid("project", "id").eq(Columns.uuid("project_portal", "project_id")))
            .and(Columns.uuid("project", "org_id").eq(Columns.uuid("project_portal", "org_id")))
            .where(Columns.uuid("project", "org_id").eq(orgId.value()))
            .and(Columns.uuid("project", "id").eq(projectId))
            .and(Columns.time("project", "deleted_at").isNull())
            .and(Columns.time("project", "host_disabled_at").isNull())
            .and(Columns.uuid("project_portal", "logo_attachment_id").eq(attachmentId)));
  }

  private static String objectKey(OrgId orgId, UUID attachmentId) {
    return orgId.value() + "/" + attachmentId;
  }

  public static String canonicalUrl(UUID attachmentId) {
    return "/api/attachments/" + attachmentId;
  }

  private record Row(String objectKey, String filename, String contentType, long byteSize) {}
}
