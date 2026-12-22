package com.bookhub.library.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaYearlyGoalRepository extends JpaRepository<YearlyGoalEntity, UUID> {

  Optional<YearlyGoalEntity> findByUserIdAndYear(UUID userId, int year);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT g FROM YearlyGoalEntity g WHERE g.userId = :userId AND g.year = :year")
  Optional<YearlyGoalEntity> findByUserIdAndYearForUpdate(
      @Param("userId") UUID userId, @Param("year") int year);
}
