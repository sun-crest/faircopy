package faircopy.server;

/** 与 Flyway 最新迁移版本一致。Worker 只核对，不执行迁移。 */
public final class SchemaVersion {

  public static final String LATEST = "1";

  private SchemaVersion() {}
}
