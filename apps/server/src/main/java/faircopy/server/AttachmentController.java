package faircopy.server;

import static faircopy.server.AccountController.requireWorkspace;

import faircopy.attachment.Attachment;
import faircopy.attachment.AttachmentContent;
import faircopy.attachment.Attachments;
import faircopy.identity.ActiveSession;
import faircopy.identity.DomainException;
import faircopy.org.Accounts;
import faircopy.project.PortalSite;
import faircopy.project.PortalSites;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 附件上传只允许工作区会话；读取按主机分流。门户分支的组织与项目来自主机解析， 不接受客户端参数。两种主机上的不存在响应相同。 */
@RestController
@Profile("api")
class AttachmentController {

  private final Accounts accounts;
  private final Attachments attachments;
  private final PortalSites sites;

  AttachmentController(Accounts accounts, Attachments attachments, PortalSites sites) {
    this.accounts = accounts;
    this.attachments = attachments;
    this.sites = sites;
  }

  @PostMapping(path = "/api/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  UploadedAttachment upload(
      @RequestParam(name = "projectId", required = false) String projectIdRaw,
      @RequestPart(name = "file", required = false) MultipartFile file,
      HttpServletRequest request)
      throws IOException {
    requireWorkspace(request);
    ActiveSession session = current(request);
    if (file == null || file.isEmpty()) {
      throw DomainException.invalid("请选择文件");
    }
    Attachment attachment =
        attachments.upload(
            session.orgId(),
            session.userId(),
            projectId(projectIdRaw),
            file.getOriginalFilename(),
            file.getContentType(),
            file.getBytes());
    return new UploadedAttachment(attachment.id().toString(), attachment.url());
  }

  @GetMapping("/api/attachments/{attachmentId}")
  ResponseEntity<InputStreamResource> download(
      @PathVariable UUID attachmentId, HttpServletRequest request) {
    AttachmentContent content = open(attachmentId, request);
    InputStream stream = content.stream();
    return ResponseEntity.ok()
        .contentType(mediaType(content.contentType()))
        .contentLength(content.byteSize())
        .cacheControl(CacheControl.noStore())
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline()
                .filename(content.filename(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "sandbox; default-src 'none'")
        .body(new InputStreamResource(stream));
  }

  private AttachmentContent open(UUID attachmentId, HttpServletRequest request) {
    Object surface = request.getAttribute(HostFilter.SURFACE);
    if (HostFilter.WORKSPACE.equals(surface)) {
      ActiveSession session = current(request);
      return attachments.openForWorkspace(session.orgId(), session.userId(), attachmentId);
    }
    if (HostFilter.PORTAL.equals(surface)) {
      Object label = request.getAttribute(HostFilter.LABEL);
      if (!(label instanceof String hostLabel) || hostLabel.isBlank()) {
        throw DomainException.notFound();
      }
      PortalSite site = sites.resolve(hostLabel).orElseThrow(DomainException::notFound);
      return attachments.openForPortal(site.orgId(), site.projectId(), attachmentId);
    }
    throw DomainException.notFound();
  }

  private ActiveSession current(HttpServletRequest request) {
    return SessionCookies.read(request)
        .flatMap(accounts::session)
        .orElseThrow(DomainException::unauthorized);
  }

  private static UUID projectId(String raw) {
    if (raw == null || raw.isBlank()) {
      throw DomainException.notFound();
    }
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException error) {
      throw DomainException.notFound();
    }
  }

  private static MediaType mediaType(String raw) {
    try {
      return MediaType.parseMediaType(raw);
    } catch (RuntimeException error) {
      return MediaType.APPLICATION_OCTET_STREAM;
    }
  }

  record UploadedAttachment(String id, String url) {}
}
