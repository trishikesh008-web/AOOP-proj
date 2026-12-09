package com.slotsnap.facility.api;

import com.slotsnap.shared.domain.ClassId;

/**
 * Atomic seat operations. {@link #claim(ClassId)} is a single conditional UPDATE checked by rows
 * affected, which is what makes the "last seat" race safe under concurrency.
 */
public interface ClassSeats {

  boolean claim(ClassId classId);

  void release(ClassId classId);
}
