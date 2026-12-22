package com.bookhub.library.domain;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

/** Digital copy that a user attached to one of their library entries. */
@Builder(toBuilder = true)
public record BookFile(
    UUID entryId,
    UUID userId,
    UUID storageKey,
    BookFileFormat format,
    String fileName,
    long sizeBytes,
    Instant uploadedAt,
    ReadingPosition position) {

  public BookFile withPosition(final ReadingPosition newPosition) {
    return toBuilder().position(newPosition).build();
  }
}
