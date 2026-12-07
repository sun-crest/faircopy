package faircopy.server;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Profile("api")
@RestController
class HealthController {

  @GetMapping("/api/health")
  HealthResponse health() {
    return new HealthResponse("ok");
  }

  record HealthResponse(String status) {}
}
