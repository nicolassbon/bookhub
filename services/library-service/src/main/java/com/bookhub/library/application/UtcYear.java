package com.bookhub.library.application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/** UTC calendar-year boundaries shared by the finished-year filter and the yearly goal. */
final class UtcYear {

  private UtcYear() {}

  static int of(final Instant instant) {
    return instant.atZone(ZoneOffset.UTC).getYear();
  }

  static Instant startOf(final int year) {
    return LocalDate.of(year, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant();
  }
}
