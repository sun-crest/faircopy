package faircopy.identity;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.Field;
import org.jooq.Table;
import org.jooq.impl.DSL;

/** 手写字段引用。每条租户查询自己带上 org_id，不靠访问监听器补条件。 */
public final class Columns {

  private Columns() {}

  public static Table<?> table(String name) {
    return DSL.table(DSL.name(name));
  }

  public static Field<UUID> uuid(String name) {
    return DSL.field(DSL.name(name), UUID.class);
  }

  public static Field<UUID> uuid(String table, String name) {
    return DSL.field(DSL.name(table, name), UUID.class);
  }

  public static Field<String> text(String name) {
    return DSL.field(DSL.name(name), String.class);
  }

  public static Field<String> text(String table, String name) {
    return DSL.field(DSL.name(table, name), String.class);
  }

  public static Field<Integer> integer(String name) {
    return DSL.field(DSL.name(name), Integer.class);
  }

  public static Field<Integer> integer(String table, String name) {
    return DSL.field(DSL.name(table, name), Integer.class);
  }

  public static Field<OffsetDateTime> time(String name) {
    return DSL.field(DSL.name(name), OffsetDateTime.class);
  }

  public static Field<OffsetDateTime> time(String table, String name) {
    return DSL.field(DSL.name(table, name), OffsetDateTime.class);
  }

  public static Field<String[]> array(String name) {
    return DSL.field(DSL.name(name), String[].class);
  }

  public static Field<String[]> array(String table, String name) {
    return DSL.field(DSL.name(table, name), String[].class);
  }
}
