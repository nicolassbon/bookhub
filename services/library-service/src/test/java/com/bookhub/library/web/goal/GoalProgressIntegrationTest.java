package com.bookhub.library.web.goal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookhub.library.application.DeleteLibraryEntryService;
import com.bookhub.library.domain.GoalStatus;
import com.bookhub.library.infrastructure.client.CatalogBook;
import com.bookhub.library.infrastructure.client.CatalogServiceClient;
import com.bookhub.library.infrastructure.persistence.JpaYearlyGoalRepository;
import com.bookhub.library.infrastructure.persistence.YearlyGoalEntity;
import com.bookhub.library.support.PostgreSqlIntegrationTest;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

@AutoConfigureMockMvc
class GoalProgressIntegrationTest extends PostgreSqlIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private JpaYearlyGoalRepository jpaYearlyGoalRepository;

  @Autowired private DeleteLibraryEntryService deleteLibraryEntryService;
  @Autowired private TransactionTemplate transactionTemplate;

  @MockitoBean private CatalogServiceClient catalogServiceClient;

  private static final int CURRENT_YEAR = Year.now(ZoneOffset.UTC).getValue();
  private static final long OVERLAP_MILLIS = 1_000;
  private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");
  private static final UUID BOOK_ID = UUID.fromString("00000000-0000-0000-0000-000000000020");
  private static final UUID OTHER_BOOK_ID = UUID.fromString("00000000-0000-0000-0000-000000000021");

  private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor authenticatedJwt() {
    return jwt().jwt(builder -> builder.subject(USER_ID.toString()));
  }

  @Test
  @DisplayName("Completing a book increments the yearly goal progress")
  void completingBookShouldIncrementGoal() throws Exception {
    when(catalogServiceClient.findBookById(BOOK_ID))
        .thenReturn(Optional.of(new CatalogBook(BOOK_ID, "Domain-Driven Design", null, 560)));

    mockMvc
        .perform(
            put("/api/v1/goals/yearly")
                .with(authenticatedJwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"year": %d, "targetBooks": 5}
                    """
                        .formatted(CURRENT_YEAR)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.targetBooks").value(5))
        .andExpect(jsonPath("$.completedBooks").value(0));

    final MvcResult addResult =
        mockMvc
            .perform(
                post("/api/v1/library/books")
                    .with(authenticatedJwt())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"bookId": "00000000-0000-0000-0000-000000000020", "initialState": "READING"}
                        """))
            .andExpect(status().isCreated())
            .andReturn();

    final String entryId =
        com.jayway.jsonpath.JsonPath.read(
            addResult.getResponse().getContentAsString(), "$.entryId");

    mockMvc
        .perform(
            patch("/api/v1/library/books/{entryId}/progress", entryId)
                .with(authenticatedJwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"pagesRead": 560}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.readingState").value("READ"))
        .andExpect(jsonPath("$.completionPercentage").value(100));

    mockMvc
        .perform(
            get("/api/v1/goals/yearly")
                .with(authenticatedJwt())
                .param("year", String.valueOf(CURRENT_YEAR)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedBooks").value(1))
        .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

    assertThat(jpaYearlyGoalRepository.findByUserIdAndYear(USER_ID, CURRENT_YEAR))
        .isPresent()
        .hasValueSatisfying(g -> assertThat(g.getCompletedBooks()).isEqualTo(1));
  }

  @Test
  @DisplayName("Upsert yearly goal: updating target adjusts same goal")
  void upsertGoalUpdatesExistingTarget() throws Exception {
    mockMvc
        .perform(
            put("/api/v1/goals/yearly")
                .with(authenticatedJwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"year": 2025, "targetBooks": 10}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.targetBooks").value(10));

    mockMvc
        .perform(
            put("/api/v1/goals/yearly")
                .with(authenticatedJwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"year": 2025, "targetBooks": 20}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.targetBooks").value(20));

    final long count =
        jpaYearlyGoalRepository.findAll().stream()
            .filter(g -> g.getUserId().equals(USER_ID) && g.getYear() == 2025)
            .count();
    assertThat(count).isEqualTo(1);
  }

  @Test
  @DisplayName("Deleting, re-adding and finishing the same book counts it once")
  void readdingAFinishedBookDoesNotCountItTwice() throws Exception {
    final UUID userId = UUID.randomUUID();
    putGoal(userId, 5, 0);
    final String firstEntry = finishBook(userId, BOOK_ID);
    expectCompletedBooks(userId, 1);

    deleteEntry(userId, firstEntry);
    expectCompletedBooks(userId, 0);

    finishBook(userId, BOOK_ID);
    expectCompletedBooks(userId, 1);
  }

  @Test
  @DisplayName("Deleting a finished book reopens an achieved goal")
  void deletingAFinishedBookReopensAnAchievedGoal() throws Exception {
    final UUID userId = UUID.randomUUID();
    putGoal(userId, 1, 0);
    final String entryId = finishBook(userId, BOOK_ID);
    assertThat(goalOf(userId).getStatus()).isEqualTo(GoalStatus.ACHIEVED);

    deleteEntry(userId, entryId);

    assertThat(goalOf(userId).getStatus()).isEqualTo(GoalStatus.IN_PROGRESS);
  }

  @Test
  @DisplayName("Progress keeps counting past the target")
  void progressCountsBooksFinishedBeyondTheTarget() throws Exception {
    final UUID userId = UUID.randomUUID();
    putGoal(userId, 1, 0);
    final String firstEntry = finishBook(userId, BOOK_ID);
    finishBook(userId, OTHER_BOOK_ID);
    expectCompletedBooks(userId, 2);

    deleteEntry(userId, firstEntry);

    expectCompletedBooks(userId, 1);
    assertThat(goalOf(userId).getStatus()).isEqualTo(GoalStatus.ACHIEVED);
  }

  @Test
  @DisplayName("A new goal counts the books already finished that year")
  void newGoalCountsBooksAlreadyFinishedThatYear() throws Exception {
    final UUID userId = UUID.randomUUID();
    finishBook(userId, BOOK_ID);

    putGoal(userId, 5, 1);
  }

  @Test
  @DisplayName("Changing the target recounts the finished books")
  void changingTheTargetRecountsFinishedBooks() throws Exception {
    final UUID userId = UUID.randomUUID();
    putGoal(userId, 5, 0);
    finishBook(userId, BOOK_ID);
    final YearlyGoalEntity stale = goalOf(userId);
    stale.setCompletedBooks(0);
    jpaYearlyGoalRepository.save(stale);

    putGoal(userId, 10, 1);
  }

  @Test
  @DisplayName("Overlapping deletions leave the right count")
  void overlappingDeletionsLeaveTheRightCount() throws Exception {
    final UUID userId = UUID.randomUUID();
    putGoal(userId, 5, 0);
    final UUID firstEntry = UUID.fromString(finishBook(userId, BOOK_ID));
    final UUID secondEntry = UUID.fromString(finishBook(userId, OTHER_BOOK_ID));

    final CompletableFuture<Void> second =
        transactionTemplate.execute(
            status -> {
              deleteLibraryEntryService.execute(userId, firstEntry);
              final CompletableFuture<Void> overlapping =
                  CompletableFuture.runAsync(
                      () -> deleteLibraryEntryService.execute(userId, secondEntry));
              // Without serialization it finishes here, before the first deletion is committed.
              overlapping
                  .copy()
                  .completeOnTimeout(null, OVERLAP_MILLIS, TimeUnit.MILLISECONDS)
                  .join();
              return overlapping;
            });
    second.get(10, TimeUnit.SECONDS);

    expectCompletedBooks(userId, 0);
  }

  private void putGoal(final UUID userId, final int targetBooks, final int expectedCompleted)
      throws Exception {
    mockMvc
        .perform(
            put("/api/v1/goals/yearly")
                .with(jwtOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"year": %d, "targetBooks": %d}
                    """
                        .formatted(CURRENT_YEAR, targetBooks)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedBooks").value(expectedCompleted));
  }

  private String finishBook(final UUID userId, final UUID bookId) throws Exception {
    when(catalogServiceClient.findBookById(bookId))
        .thenReturn(Optional.of(new CatalogBook(bookId, "Domain-Driven Design", null, 560)));
    final MvcResult added =
        mockMvc
            .perform(
                post("/api/v1/library/books")
                    .with(jwtOf(userId))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"bookId": "%s", "initialState": "READING"}
                        """
                            .formatted(bookId)))
            .andExpect(status().isCreated())
            .andReturn();
    final String entryId =
        com.jayway.jsonpath.JsonPath.read(added.getResponse().getContentAsString(), "$.entryId");
    mockMvc
        .perform(
            patch("/api/v1/library/books/{entryId}/state", entryId)
                .with(jwtOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"state": "READ"}
                    """))
        .andExpect(status().isOk());
    return entryId;
  }

  private void deleteEntry(final UUID userId, final String entryId) throws Exception {
    mockMvc
        .perform(delete("/api/v1/library/books/{entryId}", entryId).with(jwtOf(userId)))
        .andExpect(status().isNoContent());
  }

  private void expectCompletedBooks(final UUID userId, final int expected) {
    assertThat(goalOf(userId).getCompletedBooks()).isEqualTo(expected);
  }

  private YearlyGoalEntity goalOf(final UUID userId) {
    return jpaYearlyGoalRepository.findByUserIdAndYear(userId, CURRENT_YEAR).orElseThrow();
  }

  private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtOf(final UUID userId) {
    return jwt().jwt(builder -> builder.subject(userId.toString()));
  }
}
