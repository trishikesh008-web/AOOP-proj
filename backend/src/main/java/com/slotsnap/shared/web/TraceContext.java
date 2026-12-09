package com.slotsnap.shared.web;

import org.slf4j.MDC;

/** Access to the current request's trace id (also written to every log line). */
public final class TraceContext {

  public static final String MDC_KEY = "traceId";

  private TraceContext() {}

  public static String currentTraceId() {
    String value = MDC.get(MDC_KEY);
    return value == null ? "no-trace" : value;
  }
}
