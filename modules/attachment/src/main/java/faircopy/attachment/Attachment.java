package faircopy.attachment;

import java.util.UUID;

/** 上传成功后返回的附件标识与规范地址。 */
public record Attachment(UUID id, String url, String filename, String contentType, long byteSize) {}
