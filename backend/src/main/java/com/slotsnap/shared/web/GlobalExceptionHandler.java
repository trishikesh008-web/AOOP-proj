package com.slotsnap.shared.web;

import com.slotsnap.identity.app.AccountLockedException;
import com.slotsnap.payments.domain.PaymentDeclinedException;
import com.slotsnap.shared.domain.DomainException;
import com.slotsnap.shared.domain.InvariantViolationException;
import com.slotsnap.shared.domain.PostconditionViolationException;
import com.slotsnap.shared.domain.PreconditionViolationException;
import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Maps every failure to the shared {@link ApiError} envelope with an appropriate status. */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(NotAuthenticatedException.class)
  public ResponseEntity<ApiError> unauthenticated(NotAuthenticatedException ex) {
    return error(HttpStatus.UNAUTHORIZED, ex.code(), ex.getMessage());
  }

  @ExceptionHandler(NotFoundException.class)
  public ResponseEntity<ApiError> notFound(NotFoundException ex) {
    return error(HttpStatus.NOT_FOUND, ex.code(), ex.getMessage());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> validation(MethodArgumentNotValidException ex) {
    List<ApiError.FieldError> fields =
        ex.getBindingResult().getFieldErrors().stream()
            .map(fe -> new ApiError.FieldError(fe.getField(), fe.getDefaultMessage()))
            .toList();
    return ResponseEntity.badRequest()
        .body(
            new ApiError("VALIDATION_FAILED", "Request validation failed", fields, trace(), now()));
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class,
    MissingRequestHeaderException.class
  })
  public ResponseEntity<ApiError> badRequest(Exception ex) {
    return error(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Malformed or missing request data");
  }

  @ExceptionHandler(UnprocessableRequestException.class)
  public ResponseEntity<ApiError> unprocessable(UnprocessableRequestException ex) {
    return error(HttpStatus.UNPROCESSABLE_ENTITY, ex.code(), ex.getMessage());
  }

  @ExceptionHandler({
    PreconditionViolationException.class,
    PostconditionViolationException.class,
    InvariantViolationException.class
  })
  public ResponseEntity<ApiError> contract(DomainException ex) {
    return error(HttpStatus.UNPROCESSABLE_ENTITY, ex.code(), ex.getMessage());
  }

  @ExceptionHandler(DomainException.class)
  public ResponseEntity<ApiError> domain(DomainException ex) {
    String code = ex.code();
    HttpStatus status =
        code.endsWith("NOT_FOUND")
            ? HttpStatus.NOT_FOUND
            : code.startsWith("FORBIDDEN") ? HttpStatus.FORBIDDEN : HttpStatus.CONFLICT;
    return error(status, code, ex.getMessage());
  }

  @ExceptionHandler({
    DataIntegrityViolationException.class,
    OptimisticLockingFailureException.class,
    OptimisticLockException.class
  })
  public ResponseEntity<ApiError> conflict(Exception ex) {
    String message = ex.getMessage() == null ? "" : ex.getMessage();
    if (message.contains("booking_court_no_overlap")
        || message.contains("booking_member_no_overlap")) {
      return error(
          HttpStatus.CONFLICT,
          "SLOT_JUST_TAKEN",
          "That slot was just booked by someone else. Pick one of the nearby alternatives.");
    }
    if (message.contains("booking_idempotency")
        || message.contains("booking_class_member_active")) {
      return error(HttpStatus.CONFLICT, "DUPLICATE_BOOKING", "This booking already exists");
    }
    if (message.contains("class_capacity_respected")) {
      return error(HttpStatus.CONFLICT, "CLASS_FULL", "The class is full");
    }
    return error(HttpStatus.CONFLICT, "CONFLICT", "The request conflicted with another change");
  }

  @ExceptionHandler(PaymentDeclinedException.class)
  public ResponseEntity<ApiError> paymentDeclined(PaymentDeclinedException ex) {
    return error(HttpStatus.PAYMENT_REQUIRED, ex.code(), ex.getMessage());
  }

  @ExceptionHandler(AccountLockedException.class)
  public ResponseEntity<ApiError> locked(AccountLockedException ex) {
    return ResponseEntity.status(HttpStatus.LOCKED)
        .body(
            ApiError.of(
                "ACCOUNT_LOCKED",
                "Too many failed attempts. Try again after " + ex.lockedUntil(),
                trace()));
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ApiError> denied(AccessDeniedException ex) {
    return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not allowed to perform this action");
  }

  @ExceptionHandler(NoHandlerFoundException.class)
  public ResponseEntity<ApiError> noHandler(NoHandlerFoundException ex) {
    return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Endpoint not found");
  }

  /** A missing static file such as an old asset name answers 404, not 500. */
  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ApiError> noResource(NoResourceFoundException ex) {
    return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found");
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> unexpected(Exception ex, HttpServletRequest request) {
    log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), ex);
    return error(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "INTERNAL_ERROR",
        "Something went wrong. Quote trace id " + trace() + " to support.");
  }

  private ResponseEntity<ApiError> error(HttpStatus status, String code, String message) {
    return ResponseEntity.status(status)
        .body(new ApiError(code, message, List.of(), trace(), now()));
  }

  private static String trace() {
    return TraceContext.currentTraceId();
  }

  private static java.time.Instant now() {
    return java.time.Instant.now();
  }
}
