package faircopy.server;

import faircopy.attachment.AttachmentStore;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** MinIO/S3 适配。path-style，桶私有，字节只经 API 流出，不发预签名 URL。 */
final class S3AttachmentStore implements AttachmentStore, AutoCloseable {

  private static final Logger log = LoggerFactory.getLogger(S3AttachmentStore.class);

  private final S3Client client;
  private final String bucket;

  S3AttachmentStore(FaircopyProperties.S3 config) {
    this.bucket = config.getBucket();
    this.client =
        S3Client.builder()
            .endpointOverride(URI.create(config.getEndpoint()))
            .region(Region.US_EAST_1)
            .credentialsProvider(
                StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(config.getAccessKey(), config.getSecretKey())))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .httpClientBuilder(
                Apache5HttpClient.builder()
                    .connectionTimeToLive(Duration.ofSeconds(30))
                    .maxConnections(16))
            .build();
    ensureBucket();
  }

  @Override
  public void put(String objectKey, byte[] content, String contentType) {
    client.putObject(
        request -> request.bucket(bucket).key(objectKey).contentType(contentType),
        RequestBody.fromBytes(content));
  }

  @Override
  public Optional<InputStream> open(String objectKey) {
    try {
      return Optional.of(client.getObject(request -> request.bucket(bucket).key(objectKey)));
    } catch (NoSuchKeyException missing) {
      return Optional.empty();
    } catch (S3Exception error) {
      if (error.statusCode() == 404) {
        return Optional.empty();
      }
      throw error;
    }
  }

  @Override
  public void delete(String objectKey) {
    try {
      client.deleteObject(request -> request.bucket(bucket).key(objectKey));
    } catch (S3Exception | SdkClientException error) {
      // 清理失败不能覆盖触发清理的原始异常；日志保留 objectKey 供对账。
      log.warn("删除对象失败 {}", objectKey, error);
    }
  }

  @Override
  public void close() {
    client.close();
  }

  private void ensureBucket() {
    for (int attempt = 1; attempt <= 30; attempt++) {
      try {
        client.headBucket(request -> request.bucket(bucket));
        enforcePrivateBucket();
        return;
      } catch (NoSuchBucketException missing) {
        createBucket();
        enforcePrivateBucket();
        return;
      } catch (S3Exception error) {
        if (error.statusCode() == 404) {
          createBucket();
          enforcePrivateBucket();
          return;
        }
        log.warn("对象存储尚未就绪（第 {} 次）: {}", attempt, error.getMessage());
      } catch (SdkClientException error) {
        log.warn("对象存储尚未就绪（第 {} 次）: {}", attempt, error.getMessage());
      }
      sleep();
    }
    throw new IllegalStateException("无法连接对象存储或确保桶存在: " + bucket);
  }

  private void createBucket() {
    try {
      client.createBucket(request -> request.bucket(bucket));
    } catch (BucketAlreadyOwnedByYouException | BucketAlreadyExistsException ignored) {
      // 另一个实例先建好了桶。
    }
  }

  /** 桶默认私有。每次启动重新收紧公开访问阻断，收回后来被改成公开的 ACL 或桶策略。 部分 S3 兼容实现不支持这个接口；记录后继续，应用仍然只用自己的凭据读写。 */
  private void enforcePrivateBucket() {
    try {
      client.putPublicAccessBlock(
          request ->
              request
                  .bucket(bucket)
                  .publicAccessBlockConfiguration(
                      config ->
                          config
                              .blockPublicAcls(true)
                              .ignorePublicAcls(true)
                              .blockPublicPolicy(true)
                              .restrictPublicBuckets(true)));
    } catch (S3Exception | SdkClientException error) {
      // MinIO 等实现没有这个接口；桶本身仍是私有，应用只用自己的凭据读写。
      log.info("对象存储不支持公开访问阻断，继续按私有桶使用 {}: {}", bucket, error.getMessage());
    }
  }

  private static void sleep() {
    try {
      Thread.sleep(1000);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("等待对象存储时被中断", interrupted);
    }
  }
}
