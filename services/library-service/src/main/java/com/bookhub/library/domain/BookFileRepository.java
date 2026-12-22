package com.bookhub.library.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookFileRepository {
  BookFile save(BookFile bookFile);

  Optional<BookFile> findByEntryId(UUID entryId);

  List<BookFile> findByUserId(UUID userId);

  void deleteByEntryId(UUID entryId);
}
