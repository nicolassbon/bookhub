package com.bookhub.catalog.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookhub.catalog.support.SharedPostgreSql;
import com.bookhub.catalog.support.TestRsaKeys;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Testcontainers(disabledWithoutDocker = true)
class DemoSeedIntegrationTest {

  @DynamicPropertySource
  static void configureProperties(final DynamicPropertyRegistry registry) {
    SharedPostgreSql.useDatabase(registry, "demo");
    registry.add("jwt.issuer", () -> "http://test-issuer");
    registry.add("jwt.audience", () -> "bookhub-client");
    registry.add("jwt.rsa.public-key", () -> TestRsaKeys.PUBLIC_2048);
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private Flyway flyway;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void shouldServeDemoBooksWithTheirFixedIds() throws Exception {
    assertThat(countBooks("id::text LIKE 'b0000000-0000-4000-8000-%'")).isEqualTo(30);

    mockMvc
        .perform(get("/api/v1/books/b0000000-0000-4000-8000-000000000015"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Dune"))
        .andExpect(jsonPath("$.authorName").value("Frank Herbert"))
        .andExpect(jsonPath("$.sourceReference").value("OL893414W"));
  }

  @Test
  void shouldLoadTheCuratedCatalogWithSpanishAndOriginalTitles() throws Exception {
    assertThat(countBooks("true")).isGreaterThan(5000);

    for (final String query : List.of("codigo limpio", "clean code")) {
      mockMvc
          .perform(get("/api/v1/books").queryParam("q", query))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$[0].id").value("b0000000-0000-4000-8000-000000000001"))
          .andExpect(jsonPath("$[0].title").value("Código limpio"));
    }
  }

  @Test
  void shouldKeepIdsAndNotDuplicateBooksWhenMigratingAgain() {
    final Integer booksBefore = countBooks("true");
    jdbcTemplate.update(
        "DELETE FROM flyway_schema_history WHERE script = 'R__curated_catalog.sql'");

    flyway.migrate();

    assertThat(countBooks("true")).isEqualTo(booksBefore);
    assertThat(countBooks("id::text LIKE 'b0000000-0000-4000-8000-%'")).isEqualTo(30);
  }

  private Integer countBooks(final String condition) {
    return jdbcTemplate.queryForObject(
        "SELECT count(*) FROM books WHERE " + condition, Integer.class);
  }
}
