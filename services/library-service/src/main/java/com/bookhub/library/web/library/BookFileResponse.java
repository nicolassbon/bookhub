package com.bookhub.library.web.library;

import com.bookhub.library.domain.BookFile;
import com.bookhub.library.domain.BookFileFormat;
import com.bookhub.library.domain.ReadingPosition;
import java.time.Instant;
import java.util.UUID;

public record BookFileResponse(
    UUID entryId,
    BookFileFormat format,
    String fileName,
    long sizeBytes,
    Instant uploadedAt,
    PositionResponse position) {

  public record PositionResponse(String location, double fraction, Instant updatedAt) {}

  public static BookFileResponse from(final BookFile file) {
    final ReadingPosition position = file.position();
    return new BookFileResponse(
        file.entryId(),
        file.format(),
        file.fileName(),
        file.sizeBytes(),
        file.uploadedAt(),
        position == null
            ? null
            : new PositionResponse(position.location(), position.fraction(), position.updatedAt()));
  }
}
