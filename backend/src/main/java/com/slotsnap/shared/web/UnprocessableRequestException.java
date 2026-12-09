package com.slotsnap.shared.web;

import com.slotsnap.shared.domain.DomainException;

/** A syntactically valid request breaks a business rule (HTTP 422). */
public class UnprocessableRequestException extends DomainException {

  public UnprocessableRequestException(String code, String message) {
    super(code, message);
  }
}
