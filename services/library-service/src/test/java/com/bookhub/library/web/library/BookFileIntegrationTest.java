package com.bookhub.library.web.library;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookhub.library.domain.BookSnapshot;
import com.bookhub.library.domain.ReadingState;
import com.bookhub.library.domain.UserBook;
import com.bookhub.library.domain.UserBookRepository;
import com.bookhub.library.support.PostgreSqlIntegrationTest;
import com.bookhub.library.support.TestBookFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@AutoConfigureMockMvc
class BookFileIntegrationTest extends PostgreSqlIntegrationTest {

  private static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID OTHER_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000009");
  private static final byte[] PDF = "%PDF-1.7 first".getBytes(StandardCharsets.US_ASCII);
  private static final String FILE = "/api/v1/library/books/{id}/file";

  @TempDir static Path directory;

  @Autowired private MockMvc mockMvc;
  @Autowired private UserBookRepository userBookRepository;

  @DynamicPropertySource
  static void useTemporaryDirectory(final DynamicPropertyRegistry registry) {
    registry.add("library.files.directory", directory::toString);
  }

  @BeforeEach
  void emptyDirectory() throws IOException {
    try (Stream<Path> files = Files.list(directory)) {
      for (final Path file : files.toList()) {
        Files.delete(file);
      }
    }
  }

  @Test
  void ownerUploadsAndDownloadsTheFile() throws Exception {
    final UserBook entry = save(ReadingState.READING, 100);

    upload(entry, OWNER_ID, "Clean Code.epub", TestBookFiles.epub())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.entryId").value(entry.getId().toString()))
        .andExpect(jsonPath("$.format").value("EPUB"))
        .andExpect(jsonPath("$.fileName").value("Clean Code.epub"))
        .andExpect(jsonPath("$.sizeBytes").value(TestBookFiles.epub().length))
        .andExpect(jsonPath("$.position").value(nullValue()));

    mockMvc
        .perform(get(FILE + "/content", entry.getId()).with(userJwt(OWNER_ID)))
        .andExpect(status().isOk())
        .andExpect(content().contentType("application/epub+zip"))
        .andExpect(content().bytes(TestBookFiles.epub()))
        .andExpect(header().string("Content-Disposition", containsString("attachment")))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"));

    mockMvc
        .perform(get("/api/v1/library/me/files").with(userJwt(OWNER_ID)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].entryId").value(entry.getId().toString()));
    mockMvc
        .perform(get("/api/v1/library/me/files").with(userJwt(OTHER_USER_ID)))
        .andExpect(jsonPath("$.length()").value(0));
  }

  @Test
  void anUnchangedFileIsNotSentAgain() throws Exception {
    final UserBook entry = save(ReadingState.READING, 100);
    upload(entry, OWNER_ID, "book.pdf", PDF);
    final String etag =
        mockMvc
            .perform(get(FILE + "/content", entry.getId()).with(userJwt(OWNER_ID)))
            .andExpect(header().string("Cache-Control", "no-cache, private"))
            .andReturn()
            .getResponse()
            .getHeader("ETag");

    mockMvc
        .perform(
            get(FILE + "/content", entry.getId())
                .header("If-None-Match", etag)
                .with(userJwt(OWNER_ID)))
        .andExpect(status().isNotModified());
  }

  @Test
  void anotherUserCannotTouchTheFile() throws Exception {
    final UserBook entry = save(ReadingState.READING, 100);
    upload(entry, OWNER_ID, "book.pdf", PDF).andExpect(status().isOk());

    upload(entry, OTHER_USER_ID, "other.pdf", PDF).andExpect(status().isForbidden());
    for (final HttpMethod method : new HttpMethod[] {HttpMethod.GET, HttpMethod.DELETE}) {
      final String path = method == HttpMethod.GET ? FILE + "/content" : FILE;
      mockMvc
          .perform(request(method, path, entry.getId()).with(userJwt(OTHER_USER_ID)))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.code").value("LIBRARY_ENTRY_OWNERSHIP"));
    }
    mockMvc
        .perform(get(FILE, entry.getId()).with(userJwt(OTHER_USER_ID)))
        .andExpect(status().isForbidden());
    savePosition(entry, OTHER_USER_ID, "page:2", "0.5").andExpect(status().isForbidden());
    mockMvc.perform(get(FILE + "/content", entry.getId())).andExpect(status().isUnauthorized());
    assertThat(storedFiles()).isEqualTo(1);
  }

  @Test
  void replacingTheFileDropsTheOldBytesAndThePosition() throws Exception {
    final UserBook entry = save(ReadingState.READING, 100);
    upload(entry, OWNER_ID, "book.pdf", PDF);
    savePosition(entry, OWNER_ID, "page:2", "0.5").andExpect(status().isNoContent());

    upload(entry, OWNER_ID, "book.epub", TestBookFiles.epub())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.format").value("EPUB"))
        .andExpect(jsonPath("$.position").value(nullValue()));

    assertThat(storedFiles()).isEqualTo(1);
  }

  @Test
  void removingTheFileKeepsTheEntry() throws Exception {
    final UserBook entry = save(ReadingState.READING, 100);
    upload(entry, OWNER_ID, "book.pdf", PDF);

    mockMvc
        .perform(delete(FILE, entry.getId()).with(userJwt(OWNER_ID)))
        .andExpect(status().isNoContent());

    assertThat(storedFiles()).isZero();
    assertThat(userBookRepository.findById(entry.getId())).isPresent();
    mockMvc
        .perform(get(FILE, entry.getId()).with(userJwt(OWNER_ID)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BOOK_FILE_NOT_FOUND"));
  }

  @Test
  void deletingTheEntryDeletesItsFile() throws Exception {
    final UserBook entry = save(ReadingState.READING, 100);
    upload(entry, OWNER_ID, "book.pdf", PDF);

    mockMvc
        .perform(delete("/api/v1/library/books/{id}", entry.getId()).with(userJwt(OWNER_ID)))
        .andExpect(status().isNoContent());

    assertThat(storedFiles()).isZero();
  }

  @Test
  void rejectsFilesThatAreNotBooksWithoutStoringThem() throws Exception {
    final UserBook entry = save(ReadingState.READING, 100);

    upload(entry, OWNER_ID, "book.epub", "just text".getBytes(StandardCharsets.UTF_8))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_BOOK_FILE"));
    upload(entry, OWNER_ID, "empty.pdf", new byte[0]).andExpect(status().isUnsupportedMediaType());
    mockMvc
        .perform(multipart(HttpMethod.PUT, FILE, entry.getId()).with(userJwt(OWNER_ID)))
        .andExpect(status().isBadRequest());

    assertThat(storedFiles()).isZero();
  }

  @Test
  void readingMovesTheProgressOfTheEntry() throws Exception {
    final UserBook entry = save(ReadingState.WANT_TO_READ, 200);
    upload(entry, OWNER_ID, "book.pdf", PDF);

    savePosition(entry, OWNER_ID, "page:51", "0.255").andExpect(status().isNoContent());

    mockMvc
        .perform(get(FILE, entry.getId()).with(userJwt(OWNER_ID)))
        .andExpect(jsonPath("$.position.location").value("page:51"))
        .andExpect(jsonPath("$.position.fraction").value(0.255));
    final UserBook updated = userBookRepository.findById(entry.getId()).orElseThrow();
    assertThat(updated.getPagesRead()).isEqualTo(51);
    assertThat(updated.getState()).isEqualTo(ReadingState.READING);
  }

  @Test
  void reachingTheEndDoesNotFinishTheBookByItself() throws Exception {
    final UserBook entry = save(ReadingState.READING, 200);
    upload(entry, OWNER_ID, "book.pdf", PDF);

    savePosition(entry, OWNER_ID, "page:200", "1").andExpect(status().isNoContent());

    final UserBook updated = userBookRepository.findById(entry.getId()).orElseThrow();
    assertThat(updated.getPagesRead()).isEqualTo(199);
    assertThat(updated.getState()).isEqualTo(ReadingState.READING);
  }

  @Test
  void openingAFinishedBookKeepsItFinished() throws Exception {
    final UserBook entry = save(ReadingState.READ, 200);
    upload(entry, OWNER_ID, "book.pdf", PDF);

    savePosition(entry, OWNER_ID, "page:20", "0.1").andExpect(status().isNoContent());

    final UserBook updated = userBookRepository.findById(entry.getId()).orElseThrow();
    assertThat(updated.getState()).isEqualTo(ReadingState.READ);
    assertThat(updated.getPagesRead()).isEqualTo(entry.getPagesRead());
  }

  @Test
  void readingABookOfUnknownLengthMarksItAsStarted() throws Exception {
    final UserBook entry = save(ReadingState.WANT_TO_READ, null);
    upload(entry, OWNER_ID, "book.pdf", PDF);

    savePosition(entry, OWNER_ID, "page:20", "0.1").andExpect(status().isNoContent());

    assertThat(userBookRepository.findById(entry.getId()).orElseThrow().getState())
        .isEqualTo(ReadingState.READING);
  }

  @Test
  void rejectsInvalidPositions() throws Exception {
    final UserBook entry = save(ReadingState.READING, 200);
    savePosition(entry, OWNER_ID, "page:2", "0.5").andExpect(status().isNotFound());
    upload(entry, OWNER_ID, "book.pdf", PDF);

    savePosition(entry, OWNER_ID, "page:2", "1.01").andExpect(status().isBadRequest());
    savePosition(entry, OWNER_ID, "page:2", "null").andExpect(status().isBadRequest());
    savePosition(entry, OWNER_ID, "", "0.5").andExpect(status().isBadRequest());
    savePosition(entry, OWNER_ID, "x".repeat(2001), "0.5").andExpect(status().isBadRequest());
  }

  private ResultActions upload(
      final UserBook entry, final UUID userId, final String name, final byte[] bytes)
      throws Exception {
    return mockMvc.perform(
        multipart(HttpMethod.PUT, FILE, entry.getId())
            .file(new MockMultipartFile("file", name, "application/octet-stream", bytes))
            .with(userJwt(userId)));
  }

  private ResultActions savePosition(
      final UserBook entry, final UUID userId, final String location, final String fraction)
      throws Exception {
    return mockMvc.perform(
        put(FILE + "/position", entry.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"location\":\"%s\",\"fraction\":%s}".formatted(location, fraction))
            .with(userJwt(userId)));
  }

  private long storedFiles() throws IOException {
    try (Stream<Path> files = Files.list(directory)) {
      return files.count();
    }
  }

  private UserBook save(final ReadingState state, final Integer pageCount) {
    final Instant addedAt = Instant.parse("2024-01-01T00:00:00Z");
    final boolean finished = state == ReadingState.READ;
    return userBookRepository.save(
        UserBook.rehydrate(
            null,
            OWNER_ID,
            UUID.randomUUID(),
            new BookSnapshot("Clean Code", null, pageCount),
            state,
            finished ? pageCount : 0,
            finished ? 100 : 0,
            addedAt,
            finished ? addedAt : null,
            addedAt,
            null));
  }

  private JwtRequestPostProcessor userJwt(final UUID userId) {
    return SecurityMockMvcRequestPostProcessors.jwt()
        .jwt(builder -> builder.subject(userId.toString()));
  }
}
