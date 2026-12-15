package faircopy.server;

import faircopy.attachment.AttachmentStore;
import java.io.InputStream;
import java.util.Optional;

/** 没有配置 S3 endpoint 时占位。API 仍可启动，附件上传与读取返回错误。 */
final class UnavailableAttachmentStore implements AttachmentStore {

  @Override
  public void put(String objectKey, byte[] content, String contentType) {
    throw new IllegalStateException("没有配置对象存储");
  }

  @Override
  public Optional<InputStream> open(String objectKey) {
    return Optional.empty();
  }

  @Override
  public void delete(String objectKey) {
    // 没有对象可删。
  }
}
