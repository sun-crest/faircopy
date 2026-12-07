package faircopy.identity;

import java.util.UUID;

/** 租户查询使用的组织标识。不从门户请求参数里取。 */
public record OrgId(UUID value) {
  public OrgId {
    if (value == null) {
      throw new IllegalArgumentException("org id");
    }
  }
}
