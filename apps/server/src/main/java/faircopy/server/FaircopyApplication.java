package faircopy.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class FaircopyApplication {

  public static void main(String[] args) {
    String process = System.getenv().getOrDefault("FAIRCOPY_PROCESS", "api");
    SpringApplication application = new SpringApplication(FaircopyApplication.class);
    if ("worker".equals(process)) {
      application.setWebApplicationType(WebApplicationType.NONE);
      application.setAdditionalProfiles("worker");
    } else {
      application.setWebApplicationType(WebApplicationType.SERVLET);
      application.setAdditionalProfiles("api");
    }
    application.run(args);
  }
}
