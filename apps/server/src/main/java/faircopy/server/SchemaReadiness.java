package faircopy.server;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;

final class SchemaReadiness {

  private SchemaReadiness() {}

  static void requireCurrent(DataSource dataSource) {
    try (Connection connection = dataSource.getConnection();
        PreparedStatement statement =
            connection.prepareStatement(
                """
                select version
                from flyway_schema_history
                where success
                order by installed_rank desc
                limit 1
                """)) {
      try (ResultSet rows = statement.executeQuery()) {
        if (!rows.next() || !SchemaVersion.LATEST.equals(rows.getString(1))) {
          throw new IllegalStateException(
              "Database schema is not at version " + SchemaVersion.LATEST);
        }
      }
    } catch (SQLException error) {
      throw new IllegalStateException("Database schema is not ready", error);
    }
  }
}
