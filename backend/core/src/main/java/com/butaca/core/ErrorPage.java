package com.butaca.core;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;
import java.util.Map;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Answers for the errors that happen before any controller, so {@link ApiErrorHandler} never sees
 * them: an address that the server rejects, or a token when Keycloak does not answer.
 */
@Hidden
@RestController
class ErrorPage implements ErrorController {

    /** Not a {@code ProblemDetail}, because Spring would add the address of this page to it. */
    @RequestMapping("/error")
    ResponseEntity<Map<String, Object>> describe(@RequestAttribute(RequestDispatcher.ERROR_STATUS_CODE) int code) {
        var status = HttpStatus.valueOf(code);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(Map.of("status", code, "title", status.getReasonPhrase()));
    }
}
