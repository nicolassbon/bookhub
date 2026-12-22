package com.bookhub.library.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookhub.library.domain.UserBookRepository;
import com.bookhub.library.domain.YearlyGoal;
import com.bookhub.library.domain.YearlyGoalRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class YearlyGoalProgressServiceTest {

  private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

  @Mock private YearlyGoalRepository yearlyGoalRepository;
  @Mock private UserBookRepository userBookRepository;

  @InjectMocks private YearlyGoalProgressService service;

  @Test
  void shouldRecountTheUtcYearInWhichTheBookWasFinished() {
    final YearlyGoal goal = YearlyGoal.create(USER_ID, 2026, 12);
    when(yearlyGoalRepository.findByUserIdAndYearForUpdate(USER_ID, 2026))
        .thenReturn(Optional.of(goal));
    when(userBookRepository.countByUserIdAndFinishedBetween(
            USER_ID, Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2027-01-01T00:00:00Z")))
        .thenReturn(3L);

    final Optional<YearlyGoal> result =
        service.recalculate(USER_ID, Instant.parse("2026-12-31T23:59:59.999Z"));

    assertThat(result).containsSame(goal);
    assertThat(goal.getCompletedBooks()).isEqualTo(3);
    verify(yearlyGoalRepository).save(goal);
  }

  @Test
  void shouldDoNothingWithoutAGoalForThatYear() {
    when(yearlyGoalRepository.findByUserIdAndYearForUpdate(USER_ID, 2025))
        .thenReturn(Optional.empty());

    assertThat(service.recalculate(USER_ID, Instant.parse("2025-06-01T00:00:00Z"))).isEmpty();

    verify(yearlyGoalRepository, never()).save(any());
  }
}
