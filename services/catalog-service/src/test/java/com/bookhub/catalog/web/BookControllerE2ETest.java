package com.bookhub.catalog.web;

import static com.github.tomakehurst.wiremock.client.WireMock.exactly;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookhub.catalog.domain.Book;
import com.bookhub.catalog.domain.BookRepository;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class BookControllerE2ETest {

  static final PostgreSQLContainer POSTGRESQL_CONTAINER =
      new PostgreSQLContainer("postgres:16-alpine");

  static final WireMockServer WIRE_MOCK_SERVER =
      new WireMockServer(WireMockConfiguration.options().dynamicPort());

  static {
    POSTGRESQL_CONTAINER.start();
    WIRE_MOCK_SERVER.start();
  }

  @Autowired private MockMvc mockMvc;

  @Autowired private BookRepository bookRepository;

  @Autowired private CircuitBreaker openLibraryCircuitBreaker;

  @DynamicPropertySource
  static void configureProperties(final DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRESQL_CONTAINER::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRESQL_CONTAINER::getUsername);
    registry.add("spring.datasource.password", POSTGRESQL_CONTAINER::getPassword);
    registry.add("spring.flyway.enabled", () -> true);
    registry.add("spring.flyway.locations", () -> "classpath:db/migration");
    registry.add("catalog.providers.openlibrary.url", WIRE_MOCK_SERVER::baseUrl);
    registry.add("catalog.providers.openlibrary.circuit-breaker.minimum-number-of-calls", () -> 2);
    registry.add("catalog.providers.openlibrary.circuit-breaker.sliding-window-size", () -> 2);
    registry.add("catalog.providers.openlibrary.circuit-breaker.failure-rate-threshold", () -> 50);
    registry.add(
        "catalog.providers.openlibrary.circuit-breaker.wait-duration-open-state-ms", () -> 30000);
  }

  @AfterAll
  static void stopWireMock() {
    WIRE_MOCK_SERVER.stop();
  }

  @AfterEach
  void resetSharedState() {
    WIRE_MOCK_SERVER.resetAll();
    openLibraryCircuitBreaker.reset();
  }

  @Test
  void shouldAnswerFromTheCatalogWithoutCallingTheProvider() throws Exception {
    final Book localBook = saveBook("OL123W", "The Hobbit", "J.R.R. Tolkien");

    mockMvc
        .perform(get("/api/v1/books").queryParam("q", "hobbit tolkien"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(localBook.getId().toString()));

    WIRE_MOCK_SERVER.verify(exactly(0), WireMock.getRequestedFor(urlPathEqualTo("/search.json")));
  }

  @Test
  void shouldImportProviderResultsOnceWhenTheCatalogHasNoMatch() throws Exception {
    WIRE_MOCK_SERVER.stubFor(
        WireMock.get(urlPathEqualTo("/search.json"))
            .willReturn(
                okJson(
                    """
                {
                  "docs": [
                    {
                      "key": "/works/OL999W",
                      "title": "Unfinished Tales",
                      "author_name": ["J.R.R. Tolkien"],
                      "isbn": ["9780261102163"],
                      "cover_i": 222,
                      "first_publish_year": 1980
                    }
                  ]
                }
                """)));

    for (int attempt = 0; attempt < 2; attempt++) {
      mockMvc
          .perform(get("/api/v1/books").queryParam("q", "unfinished tales"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.length()").value(1))
          .andExpect(jsonPath("$[0].id").value(storedId("OL999W")));
    }

    WIRE_MOCK_SERVER.verify(exactly(1), WireMock.getRequestedFor(urlPathEqualTo("/search.json")));
  }

  @Test
  void shouldPersistExternalBookOnDetailFetch() throws Exception {
    WIRE_MOCK_SERVER.stubFor(
        WireMock.get(urlPathMatching("/works/OL777W.json"))
            .willReturn(
                okJson(
                    """
                        {
                          "key": "/works/OL777W",
                          "title": "Roverandom",
                          "covers": [222]
                        }
                        """)));

    mockMvc
        .perform(get("/api/v1/books/{id}", "ext:ol:OL777W"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.sourceReference").value("OL777W"))
        .andExpect(jsonPath("$.title").value("Roverandom"));

    assertThat(bookRepository.findBySourceReference("OL777W")).isPresent();
  }

  private Book saveBook(final String reference, final String title, final String author) {
    return bookRepository.save(
        Book.builder()
            .title(title)
            .authorName(author)
            .sourceReference(reference)
            .source("OPEN_LIBRARY")
            .build());
  }

  private org.hamcrest.Matcher<String> storedId(final String reference) {
    return new org.hamcrest.CustomTypeSafeMatcher<>("stored id of " + reference) {
      @Override
      protected boolean matchesSafely(final String id) {
        return bookRepository
            .findBySourceReference(reference)
            .map(book -> book.getId().toString().equals(id))
            .orElse(false);
      }
    };
  }

  @Test
  void shouldReturnInvalidProviderPayloadWhenDetailTitleIsMissing() throws Exception {
    WIRE_MOCK_SERVER.stubFor(
        WireMock.get(urlPathMatching("/works/OLMISSINGW.json"))
            .willReturn(
                okJson(
                    """
                        {
                          "key": "/works/OLMISSINGW",
                          "author_name": ["Unknown"]
                        }
                        """)));

    mockMvc
        .perform(get("/api/v1/books/{id}", "ext:ol:OLMISSINGW"))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("INVALID_PROVIDER_PAYLOAD"))
        .andExpect(jsonPath("$.path").value("/api/v1/books/ext:ol:OLMISSINGW"));
  }

  @Test
  void shouldReturnDegraded503AndShortCircuitWhenBreakerIsOpen() throws Exception {
    WIRE_MOCK_SERVER.stubFor(
        WireMock.get(urlPathMatching("/works/OLOUTAGEW.json")).willReturn(serverError()));

    mockMvc
        .perform(get("/api/v1/books/{id}", "ext:ol:OLOUTAGEW"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(header().string("Retry-After", "30"))
        .andExpect(jsonPath("$.id").value("ext:ol:OLOUTAGEW"))
        .andExpect(jsonPath("$.code").value("OPENLIBRARY_UNAVAILABLE"))
        .andExpect(jsonPath("$.degraded").value(true))
        .andExpect(jsonPath("$.retryAfterSeconds").value(30));

    mockMvc
        .perform(get("/api/v1/books/{id}", "ext:ol:OLOUTAGEW"))
        .andExpect(status().isServiceUnavailable());

    mockMvc
        .perform(get("/api/v1/books/{id}", "ext:ol:OLOUTAGEW"))
        .andExpect(status().isServiceUnavailable());

    WIRE_MOCK_SERVER.verify(
        exactly(2), WireMock.getRequestedFor(urlPathMatching("/works/OLOUTAGEW.json")));
  }
}
