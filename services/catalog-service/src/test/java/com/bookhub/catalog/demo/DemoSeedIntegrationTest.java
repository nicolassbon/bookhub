package com.bookhub.catalog.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookhub.catalog.support.TestRsaKeys;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Testcontainers(disabledWithoutDocker = true)
class DemoSeedIntegrationTest {

  @Container
  static final PostgreSQLContainer POSTGRESQL_CONTAINER =
      new PostgreSQLContainer("postgres:16-alpine");

  @DynamicPropertySource
  static void configureProperties(final DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRESQL_CONTAINER::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRESQL_CONTAINER::getUsername);
    registry.add("spring.datasource.password", POSTGRESQL_CONTAINER::getPassword);
    registry.add("jwt.issuer", () -> "http://test-issuer");
    registry.add("jwt.audience", () -> "bookhub-client");
    registry.add("jwt.rsa.public-key", () -> TestRsaKeys.PUBLIC_2048);
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private Flyway flyway;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void shouldSeedThirtyBooksServedByThePublicApi() throws Exception {
    assertThat(countBooks()).isEqualTo(30);

    mockMvc
        .perform(get("/api/v1/books/b0000000-0000-4000-8000-000000000015"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Dune"))
        .andExpect(jsonPath("$.authorName").value("Frank Herbert"))
        .andExpect(jsonPath("$.sourceReference").value("OL893414W"));
  }

  @Test
  void shouldNotDuplicateSeedWhenMigratingAgain() {
    flyway.migrate();

    assertThat(countBooks()).isEqualTo(30);
  }

  private Integer countBooks() {
    return jdbcTemplate.queryForObject("SELECT count(*) FROM books", Integer.class);
  }
}
