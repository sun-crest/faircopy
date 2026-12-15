package faircopy.server;

import faircopy.attachment.AttachmentStore;
import faircopy.attachment.Attachments;
import faircopy.attachment.ProjectAccessCheck;
import faircopy.content.published.PublishedAttachments;
import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import faircopy.project.ProjectAccess;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("api")
class AttachmentConfig {

  @Bean
  ProjectAccessCheck projectAccessCheck(ProjectAccess access) {
    return new ProjectAccessCheck() {
      @Override
      public boolean projectExists(OrgId orgId, UUID projectId) {
        return access.projectExists(orgId, projectId);
      }

      @Override
      public boolean isWriter(OrgId orgId, UUID projectId, UserId userId) {
        return access.isWriter(orgId, projectId, userId);
      }

      @Override
      public boolean isWriterInAnyProject(OrgId orgId, UserId userId) {
        return access.isWriterInAnyProject(orgId, userId);
      }
    };
  }

  @Bean
  AttachmentStore attachmentStore(FaircopyProperties properties) {
    return properties.getS3().isConfigured()
        ? new S3AttachmentStore(properties.getS3())
        : new UnavailableAttachmentStore();
  }

  @Bean
  Attachments attachments(
      DSLContext dsl,
      ProjectAccessCheck access,
      PublishedAttachments published,
      AttachmentStore store,
      FaircopyProperties properties) {
    return new Attachments(dsl, access, published, store, properties.getAttachment().getMaxBytes());
  }
}
