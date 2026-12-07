package faircopy.server;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

class WorkerSchemaTest {

  @Test
  void workerRefusesToStartBeforeFlywayHasRun() {
    try (PostgreSQLContainer postgres =
        new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"))) {
      postgres.start();
      SpringApplication application = new SpringApplication(FaircopyApplication.class);
      application.setWebApplicationType(WebApplicationType.NONE);
      application.setAdditionalProfiles("worker");
      assertThatThrownBy(
              () ->
                  application.run(
                      "--spring.datasource.url=" + postgres.getJdbcUrl(),
                      "--spring.datasource.username=" + postgres.getUsername(),
                      "--spring.datasource.password=" + postgres.getPassword()))
          .hasStackTraceContaining("Database schema is not ready");
    }
  }
}
