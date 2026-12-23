package com.bookhub.mcp.infrastructure;

import com.bookhub.mcp.application.BookDetail;
import com.bookhub.mcp.application.BookHubApi;
import com.bookhub.mcp.application.BookHubException;
import com.bookhub.mcp.application.BookSummary;
import com.bookhub.mcp.application.LibraryEntry;
import com.bookhub.mcp.application.LibrarySummary;
import com.bookhub.mcp.application.ReadingProgress;
import com.bookhub.mcp.application.ReadingState;
import com.bookhub.mcp.application.YearlyGoal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Reaches BookHub through the gateway, like any other client of the public API. */
@Slf4j
@Component
@RequiredArgsConstructor
public class HttpBookHubApi implements BookHubApi {

  private static final String LIBRARY_BOOKS = "/api/v1/library/books";
  private static final String READ_UNAVAILABLE =
      "BookHub is having problems right now. Try again later.";
  private static final String WRITE_UNAVAILABLE =
      "BookHub is having problems right now. The change may have been saved: check the library before repeating it.";

  private final RestClient bookHubRestClient;
  private final BookHubSession session;

  @Override
  public List<BookSummary> searchBooks(final String query, final Integer limit) {
    return read(
        token ->
            bookHubRestClient
                .get()
                .uri(
                    uri ->
                        uri.path("/api/v1/books")
                            .queryParam("q", "{query}")
                            .queryParamIfPresent("limit", Optional.ofNullable(limit))
                            .build(query))
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {}));
  }

  @Override
  public BookDetail getBook(final UUID bookId) {
    return read(
        token ->
            bookHubRestClient
                .get()
                .uri("/api/v1/books/{id}", bookId)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(BookDetail.class));
  }

  @Override
  public List<LibraryEntry> listLibrary(final ReadingState state, final Integer finishedYear) {
    return read(
        token ->
            bookHubRestClient
                .get()
                .uri(
                    uri ->
                        uri.path("/api/v1/library/me/books")
                            .queryParamIfPresent("state", Optional.ofNullable(state))
                            .queryParamIfPresent("finishedYear", Optional.ofNullable(finishedYear))
                            .build())
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {}));
  }

  @Override
  public LibrarySummary getLibrarySummary() {
    return read(
        token ->
            bookHubRestClient
                .get()
                .uri("/api/v1/library/me")
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(LibrarySummary.class));
  }

  @Override
  public YearlyGoal getYearlyGoal(final Integer year) {
    return read(
        token ->
            bookHubRestClient
                .get()
                .uri(
                    uri ->
                        uri.path("/api/v1/goals/yearly")
                            .queryParamIfPresent("year", Optional.ofNullable(year))
                            .build())
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(YearlyGoal.class));
  }

  @Override
  public LibraryEntry addBook(final UUID bookId, final ReadingState initialState) {
    return write(
        token ->
            bookHubRestClient
                .post()
                .uri(LIBRARY_BOOKS)
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("bookId", bookId, "initialState", initialState))
                .retrieve()
                .body(LibraryEntry.class));
  }

  @Override
  public LibraryEntry changeReadingState(final UUID entryId, final ReadingState state) {
    return write(
        token ->
            bookHubRestClient
                .patch()
                .uri(LIBRARY_BOOKS + "/{entryId}/state", entryId)
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("state", state))
                .retrieve()
                .body(LibraryEntry.class));
  }

  @Override
  public ReadingProgress updateProgress(final UUID entryId, final int pagesRead) {
    return write(
        token ->
            bookHubRestClient
                .patch()
                .uri(LIBRARY_BOOKS + "/{entryId}/progress", entryId)
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("pagesRead", pagesRead))
                .retrieve()
                .body(ReadingProgress.class));
  }

  private <T> T read(final Function<String, T> request) {
    return call(request, READ_UNAVAILABLE);
  }

  private <T> T write(final Function<String, T> request) {
    return call(request, WRITE_UNAVAILABLE);
  }

  private <T> T call(final Function<String, T> request, final String unavailableMessage) {
    final String token = signIn();
    try {
      final T answer = withRenewedSessionIfRefused(request, token);
      if (answer == null) {
        throw new BookHubException("BookHub sent an answer this server does not understand.");
      }
      return answer;
    } catch (RestClientResponseException refused) {
      throw explain(refused, unavailableMessage);
    } catch (ResourceAccessException unavailable) {
      log.warn("BookHub did not answer: {}", unavailable.getMessage());
      throw new BookHubException(unavailableMessage);
    } catch (RestClientException unreadable) {
      log.warn("BookHub sent an unreadable answer", unreadable);
      throw new BookHubException("BookHub sent an answer this server does not understand.");
    }
  }

  /** Nothing has been changed yet at this point, so every failure is safe to repeat. */
  private String signIn() {
    try {
      return session.accessToken();
    } catch (RestClientResponseException refused) {
      throw explain(refused, READ_UNAVAILABLE);
    } catch (RestClientException unavailable) {
      log.warn("BookHub did not answer when signing in: {}", unavailable.getMessage());
      throw new BookHubException(READ_UNAVAILABLE);
    }
  }

  /** A 401 means BookHub did nothing, so repeating the call is safe for writes too. */
  private <T> T withRenewedSessionIfRefused(final Function<String, T> request, final String token) {
    try {
      return request.apply(token);
    } catch (HttpClientErrorException.Unauthorized expired) {
      session.invalidate(token);
      return request.apply(signIn());
    }
  }

  private BookHubException explain(
      final RestClientResponseException refused, final String unavailableMessage) {
    final int status = refused.getStatusCode().value();
    if (!refused.getStatusCode().is4xxClientError()) {
      log.warn("BookHub failed with status {}", status);
      return new BookHubException(unavailableMessage);
    }
    return new BookHubException("BookHub refused the request: " + reason(refused, status));
  }

  private static String reason(final RestClientResponseException refused, final int status) {
    try {
      final ApiError error = refused.getResponseBodyAs(ApiError.class);
      if (error != null && error.message() != null) {
        return error.message();
      }
    } catch (RestClientException | IllegalStateException unreadable) {
      log.debug("BookHub error without a readable body, status {}", status, unreadable);
    }
    return "status " + status;
  }

  private record ApiError(String message) {}
}
