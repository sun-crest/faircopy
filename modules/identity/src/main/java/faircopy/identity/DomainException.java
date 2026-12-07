package faircopy.identity;

/** 领域规则拒绝。HTTP 只按 code 映射状态，不在适配层另写一套规则。 */
public final class DomainException extends RuntimeException {

  private final String code;
  private final String detail;

  private DomainException(String code, String detail) {
    super(detail == null ? code : detail);
    this.code = code;
    this.detail = detail;
  }

  public static DomainException notFound() {
    return new DomainException("not_found", null);
  }

  public static DomainException unauthorized() {
    return new DomainException("unauthorized", null);
  }

  public static DomainException forbidden() {
    return new DomainException("forbidden", null);
  }

  public static DomainException conflict(String detail) {
    return new DomainException("conflict", detail);
  }

  public static DomainException invalid(String detail) {
    return new DomainException("invalid", detail);
  }

  public String code() {
    return code;
  }

  public String detail() {
    return detail;
  }
}
