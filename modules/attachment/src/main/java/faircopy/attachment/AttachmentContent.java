package faircopy.attachment;

import java.io.InputStream;

/** 已授权读取的附件字节。调用方负责关闭流。 */
public record AttachmentContent(
    String filename, String contentType, long byteSize, InputStream stream) {}
