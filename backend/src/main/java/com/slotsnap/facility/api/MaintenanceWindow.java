package com.slotsnap.facility.api;

import java.time.Instant;

/** Published maintenance window for a court. */
public record MaintenanceWindow(Instant startsAt, Instant endsAt, String reason) {}
