package com.bookhub.catalog.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookhub.catalog.domain.Book;
import com.bookhub.catalog.domain.BookRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({BookPersistenceRepositoryAdapter.class, BookEntityMapper.class})
class BookPersistenceRepositoryTest {

  @Container
  static final PostgreSQLContainer POSTGRESQL_CONTAINER =
      new PostgreSQLContainer("postgres:16-alpine");

  @DynamicPropertySource
  static void configureDataSource(final DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRESQL_CONTAINER::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRESQL_CONTAINER::getUsername);
    registry.add("spring.datasource.password", POSTGRESQL_CONTAINER::getPassword);
    registry.add("spring.flyway.enabled", () -> true);
    registry.add("spring.flyway.locations", () -> "classpath:db/migration");
  }

  @Autowired private BookRepository bookRepository;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void shouldPersistAndFindBySourceReference() {
    final Book persisted = bookRepository.save(baseBook("OL123W"));

    final Optional<Book> found = bookRepository.findBySourceReference("OL123W");

    assertThat(found).isPresent();
    assertThat(found.orElseThrow().getId()).isEqualTo(persisted.getId());
  }

  @Test
  void shouldRejectDuplicatedSourceReference() {
    bookRepository.save(baseBook("OL123W"));

    assertThatThrownBy(() -> bookRepository.save(baseBook("OL123W")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldFindByMiddleSubstringInTitleAndAuthor() {
    bookRepository.save(baseBook("OL123W"));
    bookRepository.save(
        Book.builder()
            .id(UUID.randomUUID())
            .title("Clean Architecture")
            .authorName("Robert Martin")
            .isbn13("9780134494166")
            .sourceReference("OL456W")
            .source("OPEN_LIBRARY")
            .build());

    final var titleMatches = bookRepository.searchByQuery("obbi", 10);
    final var authorMatches = bookRepository.searchByQuery("mart", 10);

    assertThat(titleMatches).extracting(Book::getSourceReference).contains("OL123W");
    assertThat(authorMatches).extracting(Book::getSourceReference).contains("OL456W");
  }

  @Test
  void shouldMatchEveryWordIgnoringAccentsCaseAndPunctuation() {
    bookRepository.save(book("OL1W", "Código limpio", "Robert C. Martin"));
    bookRepository.save(book("OL2W", "Martin Eden", "Jack London"));
    bookRepository.save(book("OL3W", "Domain-Driven Design", "Eric Evans"));

    assertThat(search("CODIGO  limpio")).containsExactly("OL1W");
    assertThat(search("robert martin")).containsExactly("OL1W");
    assertThat(search("domain driven evans")).containsExactly("OL3W");
    assertThat(search("limpio evans")).isEmpty();
    assertThat(search("%")).isEmpty();
  }

  @Test
  void shouldFindABookByItsOriginalTitle() {
    bookRepository.save(book("OL1W", "Código limpio", "Robert C. Martin"));
    jdbcTemplate.update(
        "UPDATE books SET original_title = 'Clean Code' WHERE source_reference = 'OL1W'");

    assertThat(search("clean code")).containsExactly("OL1W");
  }

  @Test
  void shouldRankExactTitlesFirstAndThenByPopularity() {
    bookRepository.save(book("OL1W", "A Study of Dune", "Someone"));
    bookRepository.save(book("OL2W", "Dune Messiah", "Frank Herbert"));
    bookRepository.save(book("OL3W", "Dune Encyclopedia", "Willis McNelly"));
    bookRepository.save(book("OL4W", "Dune", "Frank Herbert"));
    jdbcTemplate.update("UPDATE books SET popularity = 500 WHERE source_reference = 'OL1W'");
    jdbcTemplate.update("UPDATE books SET popularity = 90 WHERE source_reference = 'OL2W'");

    assertThat(search("dune")).containsExactly("OL4W", "OL2W", "OL3W", "OL1W");
  }

  @Test
  void shouldInsertOnlyAbsentBooksAndReturnThemInOrder() {
    final Book existing = bookRepository.save(book("OL2W", "Kept title", "Author"));

    final List<Book> stored =
        bookRepository.saveAllIfAbsent(
            List.of(
                book("OL1W", "New", "Author"),
                book("OL2W", "Ignored title", "Author"),
                book("OL1W", "Repeated", "Author")));

    assertThat(stored).extracting(Book::getTitle).containsExactly("New", "Kept title");
    assertThat(stored.get(1).getId()).isEqualTo(existing.getId());
  }

  private List<String> search(final String query) {
    return bookRepository.searchByQuery(query, 10).stream().map(Book::getSourceReference).toList();
  }

  private static Book book(final String reference, final String title, final String author) {
    return Book.builder()
        .title(title)
        .authorName(author)
        .sourceReference(reference)
        .source("OPEN_LIBRARY")
        .build();
  }

  private Book baseBook(final String sourceReference) {
    return Book.builder()
        .id(UUID.randomUUID())
        .title("The Hobbit")
        .authorName("J.R.R. Tolkien")
        .isbn13("9780261103344")
        .sourceReference(sourceReference)
        .source("OPEN_LIBRARY")
        .coverUrl("https://covers.openlibrary.org/b/id/123-L.jpg")
        .publishedYear(1937)
        .build();
  }
}
