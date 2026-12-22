package com.bookhub.library.infrastructure.persistence;

import com.bookhub.library.domain.ReadingState;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface JpaUserBookRepository extends JpaRepository<UserBookEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<UserBookEntity> findWithLockById(UUID id);

  Optional<UserBookEntity> findByUserIdAndBookId(UUID userId, UUID bookId);

  List<UserBookEntity> findByUserId(UUID userId);

  List<UserBookEntity> findByUserIdAndState(UUID userId, ReadingState state);

  List<UserBookEntity> findByUserIdAndFinishedAtGreaterThanEqualAndFinishedAtLessThan(
      UUID userId, Instant from, Instant toExclusive);

  long countByUserIdAndFinishedAtGreaterThanEqualAndFinishedAtLessThan(
      UUID userId, Instant from, Instant toExclusive);

  long countByUserId(UUID userId);

  long countByUserIdAndState(UUID userId, ReadingState state);

  @Query("SELECT COUNT(DISTINCT u.userId) FROM UserBookEntity u")
  long countDistinctUserIds();

  long countByState(ReadingState state);
}
