package com.bookhub.library.domain;

import java.time.Instant;
import java.util.Objects;

/** Where the reader stopped: an opaque location owned by the client plus the share already read. */
public record ReadingPosition(String location, double fraction, Instant updatedAt) {

  public ReadingPosition {
    Objects.requireNonNull(location, "location must not be null");
    Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    if (!(fraction >= 0 && fraction <= 1)) {
      throw new IllegalArgumentException("fraction must be between 0 and 1");
    }
  }
}
