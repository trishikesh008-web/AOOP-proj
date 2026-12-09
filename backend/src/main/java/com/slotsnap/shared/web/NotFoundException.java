package com.slotsnap.shared.web;

import com.slotsnap.shared.domain.DomainException;

/** A requested resource does not exist (HTTP 404). */
public class NotFoundException extends DomainException {

  public NotFoundException(String code, String message) {
    super(code, message);
  }
}
