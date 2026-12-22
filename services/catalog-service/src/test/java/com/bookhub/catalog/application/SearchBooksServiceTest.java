package com.bookhub.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookhub.catalog.application.model.BookSearchItem;
import com.bookhub.catalog.domain.Book;
import com.bookhub.catalog.domain.BookRepository;
import com.bookhub.catalog.domain.SearchProvider;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class SearchBooksServiceTest {

  private static final int PROVIDER_LIMIT = 20;

  @Mock private BookRepository bookRepository;

  @Mock private SearchProvider searchProvider;

  private SearchBooksService searchBooksService;
  private SimpleMeterRegistry meterRegistry;

  @BeforeEach
  void setUp() {
    final Executor directExecutor = Runnable::run;
    meterRegistry = new SimpleMeterRegistry();
    searchBooksService =
        new SearchBooksService(bookRepository, searchProvider, directExecutor, meterRegistry);
  }

  @Test
  void shouldNotCallTheProviderWhenTheCatalogHasMatches() {
    when(bookRepository.searchByQuery("hobbit", 20)).thenReturn(List.of(book("OL1W", "Hobbit")));

    final List<BookSearchItem> result = searchBooksService.search("hobbit", 20, 0);

    assertThat(result).extracting(BookSearchItem::sourceReference).containsExactly("OL1W");
    verify(searchProvider, never()).searchAsync(any(), anyInt(), any());
  }

  @Test
  void shouldStoreProviderResultsAndReturnTheOnesThatMatchTheQuery() {
    final Book match = book("OL1W", "The Silmarillion");
    final Book unrelated = book("OL2W", "Unrelated");
    when(bookRepository.searchByQuery("silmarillion", 20))
        .thenReturn(List.of())
        .thenReturn(List.of(match));
    providerReturns("silmarillion", item("OL1W", "The Silmarillion"), item("OL2W", "Unrelated"));
    when(bookRepository.saveAllIfAbsent(anyList())).thenReturn(List.of(match, unrelated));

    final List<BookSearchItem> result = searchBooksService.search("silmarillion", 20, 0);

    assertThat(result).hasSize(1);
    assertThat(result.getFirst().id()).isEqualTo(match.getId().toString());
    assertThat(savedBooks())
        .extracting(Book::getSourceReference, Book::getSource)
        .containsExactly(tuple("OL1W", "OPEN_LIBRARY"), tuple("OL2W", "OPEN_LIBRARY"));
  }

  @Test
  void shouldAskTheProviderOnlyOnceWhenItsResultsDoNotMatchTheQueryText() {
    when(bookRepository.searchByQuery(any(), eq(20))).thenReturn(List.of());
    providerReturns("codigo limpio", item("OL1W", "Clean Code"));
    when(bookRepository.saveAllIfAbsent(anyList())).thenReturn(List.of(book("OL1W", "Clean Code")));

    final List<BookSearchItem> first = searchBooksService.search("codigo limpio", 20, 0);
    final List<BookSearchItem> second = searchBooksService.search(" Codigo Limpio ", 20, 0);

    assertThat(first).extracting(BookSearchItem::title).containsExactly("Clean Code");
    assertThat(second).isEqualTo(first);
    verify(searchProvider, times(1)).searchAsync(any(), anyInt(), any());
  }

  @Test
  void shouldRetryTheProviderAfterAFailure() {
    when(bookRepository.searchByQuery("hobbit", 20)).thenReturn(List.of());
    when(searchProvider.searchAsync(eq("hobbit"), eq(PROVIDER_LIMIT), any()))
        .thenReturn(CompletableFuture.failedFuture(new RuntimeException("timeout")));

    assertThat(searchBooksService.search("hobbit", 20, 0)).isEmpty();
    assertThat(searchBooksService.search("hobbit", 20, 0)).isEmpty();

    verify(searchProvider, times(2)).searchAsync(any(), anyInt(), any());
    verify(bookRepository, never()).saveAllIfAbsent(anyList());
  }

  @Test
  void shouldReturnNoBooksWhenProviderResultsCannotBeSaved() {
    when(bookRepository.searchByQuery("hobbit", 20)).thenReturn(List.of());
    providerReturns("hobbit", item("OL1W", "The Hobbit"));
    when(bookRepository.saveAllIfAbsent(anyList()))
        .thenThrow(new DataIntegrityViolationException("invalid row"));

    assertThat(searchBooksService.search("hobbit", 20, 0)).isEmpty();
  }

  @Test
  void shouldSkipProviderResultsThatCannotBeStored() {
    when(bookRepository.searchByQuery("odd", 20)).thenReturn(List.of());
    providerReturns(
        "odd", item(null, "No reference"), item("OL1W", " "), item("OL2W", "x".repeat(300)));
    when(bookRepository.saveAllIfAbsent(anyList())).thenReturn(List.of());

    searchBooksService.search("odd", 20, 0);

    assertThat(savedBooks()).extracting(Book::getSourceReference).containsExactly("OL2W");
    assertThat(savedBooks().getFirst().getTitle()).hasSize(255);
  }

  @Test
  void shouldRecordSearchDurationMetrics() {
    when(bookRepository.searchByQuery("hobbit", 20)).thenReturn(List.of());
    providerReturns("hobbit");

    searchBooksService.search("hobbit", 20, 0);

    assertThat(meterRegistry.get("catalog.search.total.duration").timer().count()).isEqualTo(1);
    assertThat(meterRegistry.get("catalog.search.local.duration").timer().count()).isEqualTo(1);
    assertThat(meterRegistry.get("catalog.search.external.duration").timer().count()).isEqualTo(1);
  }

  @Test
  void shouldUseCandidateLimitAndApplyOffsetLimitSlice() {
    when(bookRepository.searchByQuery("book", 4))
        .thenReturn(
            List.of(book("OL1W", "1"), book("OL2W", "2"), book("OL3W", "3"), book("OL4W", "4")));

    final List<BookSearchItem> result = searchBooksService.search("book", 2, 2);

    assertThat(result).extracting(BookSearchItem::sourceReference).containsExactly("OL3W", "OL4W");
  }

  private void providerReturns(final String query, final BookSearchItem... items) {
    when(searchProvider.searchAsync(eq(query), eq(PROVIDER_LIMIT), any()))
        .thenReturn(CompletableFuture.completedFuture(List.of(items)));
  }

  @SuppressWarnings("unchecked")
  private List<Book> savedBooks() {
    final ArgumentCaptor<List<Book>> captor = ArgumentCaptor.forClass(List.class);
    verify(bookRepository).saveAllIfAbsent(captor.capture());
    return captor.getValue();
  }

  private static BookSearchItem item(final String sourceReference, final String title) {
    return new BookSearchItem(
        sourceReference, title, "Author", sourceReference, "9780261102736", null, 1977);
  }

  private static Book book(final String sourceReference, final String title) {
    return Book.builder()
        .id(UUID.randomUUID())
        .title(title)
        .authorName("Author")
        .sourceReference(sourceReference)
        .build();
  }
}
