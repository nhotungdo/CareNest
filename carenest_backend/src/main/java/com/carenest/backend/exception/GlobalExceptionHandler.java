package com.carenest.backend.exception;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.ErrorResponse;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        if (ex instanceof MethodArgumentNotValidException validation) {
            Map<String, String> fields = new LinkedHashMap<>();
            validation.getBindingResult().getFieldErrors().forEach(error ->
                    fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
            return new ResponseEntity<>(ApiResponse.error("Validation failed", new ErrorResponse(fields)),
                    headers, status);
        }
        HttpStatus standard = HttpStatus.resolve(status.value());
        String message = standard == null || status.is5xxServerError()
                ? "Request could not be processed" : standard.getReasonPhrase();
        return new ResponseEntity<>(ApiResponse.error(message, null), headers, status);
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiResponse<Void>> badRequest(BadRequestException ex) {
        String message = ex.getMessage() == null || ex.getMessage().isBlank() ? "Invalid request" : ex.getMessage();
        return error(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> constraintViolation() {
        return error(HttpStatus.BAD_REQUEST, "Invalid request");
    }

    @ExceptionHandler({UnauthorizedException.class, AuthenticationException.class})
    public ResponseEntity<ApiResponse<Void>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(ApiResponse.error("Authentication failed", null));
    }

    @ExceptionHandler({ForbiddenException.class, AccessDeniedException.class})
    public ResponseEntity<ApiResponse<Void>> forbidden() {
        return error(HttpStatus.FORBIDDEN, "Access denied");
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> notFound(ResourceNotFoundException ex) {
        String message = ex.getMessage() == null || ex.getMessage().isBlank()
                ? "Resource not found" : ex.getMessage();
        return error(HttpStatus.NOT_FOUND, message);
    }

    @ExceptionHandler(ElderProfileMismatchException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> elderProfileMismatch(
            ElderProfileMismatchException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", "ELDER_PROFILE_MISMATCH");
        body.put("mismatches", ex.getMismatches());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(ex.getMessage(), body));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiResponse<Void>> conflict(ConflictException ex) {
        String message = ex.getMessage() == null || ex.getMessage().isBlank()
                ? "Request conflicts with existing data" : ex.getMessage();
        return error(HttpStatus.CONFLICT, message);
    }

    @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Void>> staleUpdate() {
        return error(HttpStatus.CONFLICT, "Dữ liệu đã thay đổi. Vui lòng tải lại.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> dataIntegrityConflict() {
        return error(HttpStatus.CONFLICT, "Request conflicts with existing data");
    }

    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ApiResponse<Void>> tooManyRequests() {
        return error(HttpStatus.TOO_MANY_REQUESTS,
                "Too many failed authentication attempts. Please try again later.");
    }

    @ExceptionHandler(NotImplementedException.class)
    public ResponseEntity<ApiResponse<Void>> notImplemented() {
        return error(HttpStatus.NOT_IMPLEMENTED, "This operation is not implemented");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> unexpected(Exception ex) {
        log.error("Unexpected API failure", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
    }

    private ResponseEntity<ApiResponse<Void>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ApiResponse.error(message, null));
    }
}
