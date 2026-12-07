package faircopy.identity;

import java.sql.SQLException;

public final class SqlExceptions {

  private SqlExceptions() {}

  public static RuntimeException uniqueOrRethrow(RuntimeException error, String message) {
    if (isUnique(error)) {
      throw DomainException.conflict(message);
    }
    throw error;
  }

  public static boolean isUnique(Throwable error) {
    Throwable current = error;
    while (current != null) {
      if (current instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }
}
