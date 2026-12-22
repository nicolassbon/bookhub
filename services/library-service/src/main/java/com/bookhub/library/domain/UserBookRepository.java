package com.bookhub.library.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserBookRepository {

  UserBook save(UserBook userBook);

  Optional<UserBook> findById(UUID id);

  /** Same as {@link #findById}, holding the entry until the transaction ends. */
  Optional<UserBook> findByIdForUpdate(UUID id);

  Optional<UserBook> findByUserIdAndBookId(UUID userId, UUID bookId);

  List<UserBook> findByUserId(UUID userId);

  List<UserBook> findByUserIdAndState(UUID userId, ReadingState state);

  List<UserBook> findByUserIdAndFinishedBetween(UUID userId, Instant from, Instant toExclusive);

  long countByUserIdAndFinishedBetween(UUID userId, Instant from, Instant toExclusive);

  long countByUserId(UUID userId);

  long countByUserIdAndState(UUID userId, ReadingState state);

  void deleteById(UUID id);
}
