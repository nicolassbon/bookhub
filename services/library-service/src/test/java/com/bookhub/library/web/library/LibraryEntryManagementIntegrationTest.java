package com.bookhub.library.web.library;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookhub.library.domain.BookSnapshot;
import com.bookhub.library.domain.ReadingState;
import com.bookhub.library.domain.Review;
import com.bookhub.library.domain.ReviewRepository;
import com.bookhub.library.domain.UserBook;
import com.bookhub.library.domain.UserBookRepository;
import com.bookhub.library.support.PostgreSqlIntegrationTest;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class LibraryEntryManagementIntegrationTest extends PostgreSqlIntegrationTest {

  private static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID OTHER_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000009");

  @Autowired private MockMvc mockMvc;
  @Autowired private UserBookRepository userBookRepository;
  @Autowired private ReviewRepository reviewRepository;

  @Test
  void ownerDeletesEntryAndItDisappearsFromTheLibrary() throws Exception {
    final UserBook deleted = save(OWNER_ID, "Dune", ReadingState.READING, null);
    final UserBook kept = save(OWNER_ID, "Neuromancer", ReadingState.READING, null);

    mockMvc
        .perform(delete("/api/v1/library/books/{id}", deleted.getId()).with(userJwt(OWNER_ID)))
        .andExpect(status().isNoContent());

    assertThat(userBookRepository.findById(deleted.getId())).isEmpty();
    assertThat(userBookRepository.findById(kept.getId())).isPresent();

    mockMvc
        .perform(delete("/api/v1/library/books/{id}", deleted.getId()).with(userJwt(OWNER_ID)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("LIBRARY_ENTRY_NOT_FOUND"));
  }

  @Test
  void deletingAnEntryKeepsTheReviewOfThatBook() throws Exception {
    final UserBook entry = save(OWNER_ID, "Dune", ReadingState.READ, "2025-03-01T00:00:00Z");
    reviewRepository.save(Review.create(OWNER_ID, entry.getBookId(), 5, "Worth every page."));

    mockMvc
        .perform(delete("/api/v1/library/books/{id}", entry.getId()).with(userJwt(OWNER_ID)))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(get("/api/v1/books/{bookId}/reviews", entry.getBookId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));
  }

  @Test
  void anotherUserCannotDeleteTheEntry() throws Exception {
    final UserBook entry = save(OWNER_ID, "Dune", ReadingState.READING, null);

    mockMvc
        .perform(delete("/api/v1/library/books/{id}", entry.getId()).with(userJwt(OTHER_USER_ID)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("LIBRARY_ENTRY_OWNERSHIP"));

    assertThat(userBookRepository.findById(entry.getId())).isPresent();
  }

  @Test
  void finishedYearSelectsEntriesFinishedWithinTheUtcCalendarYear() throws Exception {
    save(OWNER_ID, "Before", ReadingState.READ, "2024-12-31T23:59:59.999Z");
    save(OWNER_ID, "First instant", ReadingState.READ, "2025-01-01T00:00:00Z");
    save(OWNER_ID, "Last instant", ReadingState.READ, "2025-12-31T23:59:59.999Z");
    save(OWNER_ID, "After", ReadingState.READ, "2026-01-01T00:00:00Z");
    save(OWNER_ID, "Unfinished", ReadingState.READING, null);
    save(OTHER_USER_ID, "Foreign", ReadingState.READ, "2025-06-01T00:00:00Z");

    mockMvc
        .perform(
            get("/api/v1/library/me/books").param("finishedYear", "2025").with(userJwt(OWNER_ID)))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$[*].book.title").value(containsInAnyOrder("First instant", "Last instant")));
  }

  @Test
  void finishedYearCombinesWithState() throws Exception {
    save(OWNER_ID, "Finished", ReadingState.READ, "2025-03-01T00:00:00Z");
    save(OWNER_ID, "Re-reading", ReadingState.READING, "2025-04-01T00:00:00Z");

    mockMvc
        .perform(
            get("/api/v1/library/me/books")
                .param("finishedYear", "2025")
                .param("state", "READ")
                .with(userJwt(OWNER_ID)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].book.title").value(containsInAnyOrder("Finished")));
  }

  @Test
  void finishedYearOutOfRangeIsRejected() throws Exception {
    for (final String year : new String[] {"1899", "10000", "2147483647"}) {
      mockMvc
          .perform(
              get("/api/v1/library/me/books").param("finishedYear", year).with(userJwt(OWNER_ID)))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("INVALID_ARGUMENT"));
    }
  }

  private UserBook save(
      final UUID userId, final String title, final ReadingState state, final String finishedAt) {
    final Instant addedAt = Instant.parse("2024-01-01T00:00:00Z");
    return userBookRepository.save(
        UserBook.rehydrate(
            null,
            userId,
            UUID.randomUUID(),
            new BookSnapshot(title, null, 100),
            state,
            0,
            0,
            addedAt,
            finishedAt == null ? null : Instant.parse(finishedAt),
            addedAt,
            null));
  }

  private JwtRequestPostProcessor userJwt(final UUID userId) {
    return SecurityMockMvcRequestPostProcessors.jwt()
        .jwt(builder -> builder.subject(userId.toString()));
  }
}
