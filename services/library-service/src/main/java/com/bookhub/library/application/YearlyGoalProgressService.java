package com.bookhub.library.application;

import com.bookhub.library.domain.UserBookRepository;
import com.bookhub.library.domain.YearlyGoal;
import com.bookhub.library.domain.YearlyGoalRepository;
import java.time.Instant;
import java.time.Year;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class YearlyGoalProgressService {

  private final YearlyGoalRepository yearlyGoalRepository;
  private final UserBookRepository userBookRepository;

  /**
   * Recounts the goal of the year in which a book was finished. Call it after storing or removing
   * that completion.
   */
  @Transactional
  public Optional<YearlyGoal> recalculate(final UUID userId, final Instant finishedAt) {
    final int year = UtcYear.of(finishedAt);
    final Optional<YearlyGoal> goal =
        yearlyGoalRepository.findByUserIdAndYearForUpdate(userId, year);
    goal.ifPresent(
        g -> {
          g.recordCompletedBooks(countFinishedBooks(userId, year));
          yearlyGoalRepository.save(g);
          log.info(
              "Goal progress recalculated userId={} year={} completed={}/{}",
              userId,
              year,
              g.getCompletedBooks(),
              g.getTargetBooks());
        });
    return goal;
  }

  public int countFinishedBooks(final UUID userId, final int year) {
    return Math.toIntExact(
        userBookRepository.countByUserIdAndFinishedBetween(
            userId, UtcYear.startOf(year), UtcYear.startOf(year + 1)));
  }

  public Optional<YearlyGoal> findCurrentGoal(final UUID userId) {
    return yearlyGoalRepository.findByUserIdAndYear(userId, Year.now().getValue());
  }
}
