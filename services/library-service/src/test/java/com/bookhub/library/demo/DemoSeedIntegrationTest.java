package com.bookhub.library.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookhub.library.application.DeleteLibraryEntryService;
import com.bookhub.library.application.GetReviewService;
import com.bookhub.library.application.GetUserLibraryService;
import com.bookhub.library.application.GetYearlyGoalService;
import com.bookhub.library.domain.GoalStatus;
import com.bookhub.library.domain.ReadingState;
import com.bookhub.library.domain.UserBook;
import com.bookhub.library.domain.YearlyGoal;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@ActiveProfiles({"test", "demo"})
@Testcontainers
class DemoSeedIntegrationTest {

  private static final UUID DEMO_USER_ID = UUID.fromString("d0000000-0000-4000-8000-000000000001");

  @Container
  static final PostgreSQLContainer POSTGRESQL_CONTAINER =
      new PostgreSQLContainer("postgres:16-alpine");

  @DynamicPropertySource
  static void configureDataSource(final DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRESQL_CONTAINER::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRESQL_CONTAINER::getUsername);
    registry.add("spring.datasource.password", POSTGRESQL_CONTAINER::getPassword);
  }

  @Autowired private GetUserLibraryService getUserLibraryService;
  @Autowired private DeleteLibraryEntryService deleteLibraryEntryService;
  @Autowired private GetYearlyGoalService getYearlyGoalService;
  @Autowired private GetReviewService getReviewService;
  @Autowired private Flyway flyway;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void shouldSeedLibraryGoalAndReviewsForTheDemoUser() {
    final int currentYear = Year.now(ZoneOffset.UTC).getValue();

    assertThat(getUserLibraryService.getLibrarySummary(DEMO_USER_ID))
        .isEqualTo(new GetUserLibraryService.LibrarySummary(16, 5, 3, 8));

    final List<UserBook> finishedThisYear =
        getUserLibraryService.getLibraryEntriesByFinishedYear(
            DEMO_USER_ID, currentYear, ReadingState.READ);
    assertThat(finishedThisYear).hasSize(6);

    final YearlyGoal goal = getYearlyGoalService.execute(DEMO_USER_ID, currentYear).orElseThrow();
    assertThat(goal.getTargetBooks()).isEqualTo(12);
    assertThat(goal.getCompletedBooks()).isEqualTo(finishedThisYear.size());
    assertThat(goal.getStatus()).isEqualTo(GoalStatus.IN_PROGRESS);

    assertThat(count("reviews")).isEqualTo(2);
    final long reviewsOnFinishedBooks =
        finishedThisYear.stream()
            .flatMap(entry -> getReviewService.forBook(entry.getBookId()).stream())
            .filter(review -> review.isOwnedBy(DEMO_USER_ID))
            .count();
    assertThat(reviewsOnFinishedBooks).isEqualTo(2);
  }

  @Test
  void shouldNotDuplicateSeedWhenMigratingAgain() {
    flyway.migrate();

    assertThat(count("user_books")).isEqualTo(16);
    assertThat(count("yearly_goals")).isEqualTo(1);
    assertThat(count("reviews")).isEqualTo(2);
  }

  @Test
  void shouldKeepGoalInSyncWhenMigratingRestoresADeletedFinishedEntry() {
    final int currentYear = Year.now(ZoneOffset.UTC).getValue();
    final UserBook finished =
        getUserLibraryService
            .getLibraryEntriesByFinishedYear(DEMO_USER_ID, currentYear, ReadingState.READ)
            .getFirst();
    deleteLibraryEntryService.execute(DEMO_USER_ID, finished.getId());
    assertThat(completedBooks(currentYear)).isEqualTo(5);

    flyway.migrate();

    assertThat(completedBooks(currentYear)).isEqualTo(6);
  }

  @Test
  void databaseSeededWithDemoStillValidatesWithoutTheProfile() {
    final Flyway withoutDemo =
        Flyway.configure()
            .configuration(flyway.getConfiguration())
            .locations("classpath:db/migration")
            .load();

    assertThat(withoutDemo.validateWithResult().validationSuccessful).isTrue();
  }

  private int completedBooks(final int year) {
    return getYearlyGoalService.execute(DEMO_USER_ID, year).orElseThrow().getCompletedBooks();
  }

  private Integer count(final String table) {
    return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
  }
}
