package social.sphere;

import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
class Errors {
  static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource unavailable");
  }

  static void require(boolean ok) {
    if (!ok) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action denied");
  }

  static void check(boolean ok) {
    if (!ok) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid request");
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<?> status(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", e.getReason()));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  Object conflict() {
    return Map.of("error", "Conflicting record");
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  Object invalid(MethodArgumentNotValidException e) {
    var field = e.getBindingResult().getFieldError();
    if (field == null) return Map.of("error", "Invalid request");
    return Map.of("field", field.getField(), "error", field.getDefaultMessage());
  }
}
