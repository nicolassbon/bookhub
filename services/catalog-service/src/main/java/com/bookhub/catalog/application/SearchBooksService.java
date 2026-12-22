package com.bookhub.catalog.application;

import com.bookhub.catalog.application.model.BookSearchItem;
import com.bookhub.catalog.domain.Book;
import com.bookhub.catalog.domain.BookRepository;
import com.bookhub.catalog.domain.SearchProvider;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchBooksService {

  private static final int DEFAULT_LIMIT = 20;
  private static final int MAX_LIMIT = 100;

  private static final int PROVIDER_LIMIT = 20;
  private static final int MAX_TEXT_LENGTH = 255;
  private static final String PROVIDER_SOURCE = "OPEN_LIBRARY";
  private static final Duration IMPORT_CACHE_TTL = Duration.ofHours(6);
  private static final int IMPORT_CACHE_MAX_QUERIES = 1_000;

  private final BookRepository bookRepository;
  private final SearchProvider searchProvider;
  private final Executor searchExecutor;
  private final MeterRegistry meterRegistry;

  /** Provider answers whose text does not match the query, so the catalog cannot find them. */
  private final Cache<String, List<Book>> importedByQuery =
      Caffeine.newBuilder()
          .maximumSize(IMPORT_CACHE_MAX_QUERIES)
          .expireAfterWrite(IMPORT_CACHE_TTL)
          .build();

  /**
   * Searches the catalog first. The provider is asked only when the catalog has no match, and what
   * it returns is stored, so the same search gives the same books afterwards.
   */
  public List<BookSearchItem> search(final String query, final int limit, final int offset) {
    final int normalizedLimit = normalizeLimit(limit);
    final int normalizedOffset = normalizeOffset(offset);
    final int candidateLimit = normalizedLimit + normalizedOffset;

    final long start = System.nanoTime();
    List<Book> books = searchCatalog(query, candidateLimit);
    final boolean askedProvider = books.isEmpty();
    if (askedProvider) {
      books = searchProviderFallback(query, candidateLimit);
    }
    recordDuration("catalog.search.total.duration", start);

    log.info(
        "Catalog search completed query='{}' count={} askedProvider={}",
        query,
        books.size(),
        askedProvider);
    return books.stream().skip(normalizedOffset).limit(normalizedLimit).map(this::toItem).toList();
  }

  private List<Book> searchCatalog(final String query, final int candidateLimit) {
    final long start = System.nanoTime();
    try {
      return bookRepository.searchByQuery(query, candidateLimit);
    } finally {
      recordDuration("catalog.search.local.duration", start);
    }
  }

  private List<Book> searchProviderFallback(final String query, final int candidateLimit) {
    final String cacheKey = query.trim().toLowerCase(Locale.ROOT);
    final List<Book> cached = importedByQuery.getIfPresent(cacheKey);
    if (cached != null) {
      return cached;
    }

    final List<Book> imported = importFromProvider(query);
    if (imported.isEmpty()) {
      return List.of();
    }

    final List<Book> matches = searchCatalog(query, candidateLimit);
    if (!matches.isEmpty()) {
      return matches;
    }
    importedByQuery.put(cacheKey, imported);
    return imported;
  }

  private List<Book> importFromProvider(final String query) {
    final long start = System.nanoTime();
    final List<Book> found =
        searchProvider
            .searchAsync(query, PROVIDER_LIMIT, searchExecutor)
            .exceptionally(ignored -> List.of())
            .join()
            .stream()
            .filter(this::isStorable)
            .map(this::toBook)
            .toList();
    recordDuration("catalog.search.external.duration", start);
    return found.isEmpty() ? List.of() : store(query, found);
  }

  private List<Book> store(final String query, final List<Book> books) {
    try {
      return bookRepository.saveAllIfAbsent(books);
    } catch (DataAccessException exception) {
      log.error("Could not store provider results query='{}'", query, exception);
      return List.of();
    }
  }

  private boolean isStorable(final BookSearchItem item) {
    return item.sourceReference() != null && item.title() != null && !item.title().isBlank();
  }

  private Book toBook(final BookSearchItem item) {
    return Book.builder()
        .title(truncate(item.title()))
        .authorName(truncate(item.authorName()))
        .isbn13(item.isbn13())
        .sourceReference(item.sourceReference())
        .source(PROVIDER_SOURCE)
        .coverUrl(item.coverUrl())
        .publishedYear(item.publishedYear())
        .build();
  }

  private BookSearchItem toItem(final Book book) {
    return new BookSearchItem(
        book.getId().toString(),
        book.getTitle(),
        book.getAuthorName(),
        book.getSourceReference(),
        book.getIsbn13(),
        book.getCoverUrl(),
        book.getPublishedYear());
  }

  private String truncate(final String value) {
    return value == null || value.length() <= MAX_TEXT_LENGTH
        ? value
        : value.substring(0, MAX_TEXT_LENGTH);
  }

  private void recordDuration(final String timer, final long start) {
    meterRegistry.timer(timer).record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
  }

  private int normalizeLimit(final int limit) {
    if (limit <= 0) {
      return DEFAULT_LIMIT;
    }
    return Math.min(limit, MAX_LIMIT);
  }

  private int normalizeOffset(final int offset) {
    return Math.max(offset, 0);
  }
}
