package com.slotsnap.shared.web;

import com.slotsnap.shared.domain.DomainException;

/** Raised when a credential is missing or invalid (HTTP 401). */
public class NotAuthenticatedException extends DomainException {

  public NotAuthenticatedException(String message) {
    super("UNAUTHORIZED", message);
  }
}
