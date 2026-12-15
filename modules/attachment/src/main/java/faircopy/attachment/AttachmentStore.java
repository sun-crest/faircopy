package faircopy.attachment;

import java.io.InputStream;
import java.util.Optional;

/** 对象存储端口。实现放在 API 进程，领域模块不依赖具体客户端。 */
public interface AttachmentStore {

  void put(String objectKey, byte[] content, String contentType);

  Optional<InputStream> open(String objectKey);

  void delete(String objectKey);
}
