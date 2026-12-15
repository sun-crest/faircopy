package faircopy.server;

import faircopy.identity.DomainException;
import faircopy.spec.importport.OpenApiRejectedException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
@Profile("api")
class ApiExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(DomainException.class)
  ResponseEntity<Map<String, String>> domain(DomainException error) {
    int status =
        switch (error.code()) {
          case "invalid" -> 400;
          case "unauthorized" -> 401;
          case "forbidden" -> 403;
          case "not_found" -> 404;
          case "conflict" -> 409;
          default -> 500;
        };
    Map<String, String> body = new LinkedHashMap<>();
    body.put("error", error.code());
    if (error.detail() != null
        && ("invalid".equals(error.code()) || "conflict".equals(error.code()))) {
      body.put("message", error.detail());
    }
    return ResponseEntity.status(status).body(body);
  }

  @ExceptionHandler(OpenApiRejectedException.class)
  ResponseEntity<Map<String, Object>> rejected(OpenApiRejectedException error) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("error", "invalid");
    body.put("message", error.getMessage());
    body.put("errors", error.errors());
    return ResponseEntity.badRequest().body(body);
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  ResponseEntity<Map<String, String>> tooLarge(MaxUploadSizeExceededException error) {
    return ResponseEntity.badRequest().body(Map.of("error", "invalid", "message", "文件太大"));
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class
  })
  ResponseEntity<Map<String, String>> unreadable(Exception error) {
    if (error instanceof MethodArgumentTypeMismatchException) {
      return ResponseEntity.status(404).body(Map.of("error", "not_found"));
    }
    return ResponseEntity.badRequest().body(Map.of("error", "invalid", "message", "请求无法识别"));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Map<String, String>> unexpected(Exception error) {
    log.error("Unhandled request error", error);
    return ResponseEntity.status(500).body(Map.of("error", "error"));
  }
}
