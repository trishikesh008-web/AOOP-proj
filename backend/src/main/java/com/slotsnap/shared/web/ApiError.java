package com.slotsnap.shared.web;

import java.time.Instant;
import java.util.List;

/**
 * The single error envelope used by every endpoint: {@code {code, message, fieldErrors, traceId,
 * timestamp}}.
 */
public record ApiError(
    String code, String message, List<FieldError> fieldErrors, String traceId, Instant timestamp) {

  public ApiError {
    fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
  }

  public static ApiError of(String code, String message, String traceId) {
    return new ApiError(code, message, List.of(), traceId, Instant.now());
  }

  /** One invalid request field. */
  public record FieldError(String field, String message) {}
}
