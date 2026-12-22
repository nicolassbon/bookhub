package com.bookhub.identity.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookhub.identity.support.RedisIntegrationTest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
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
@ActiveProfiles({"test", "demo"})
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DemoProfileIntegrationTest extends RedisIntegrationTest {

  private static final String DEMO_EMAIL = "demo@bookhub.local";
  private static final String DEMO_PASSWORD = "DemoPassword123!";
  private static final Pattern RESET_LINK =
      Pattern.compile("http://localhost:4200/reset-password\\?token=([0-9a-f-]{36})");

  @Container
  static final PostgreSQLContainer POSTGRESQL_CONTAINER =
      new PostgreSQLContainer("postgres:16-alpine");

  @DynamicPropertySource
  static void configureProperties(final DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRESQL_CONTAINER::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRESQL_CONTAINER::getUsername);
    registry.add("spring.datasource.password", POSTGRESQL_CONTAINER::getPassword);
    configureRedis(registry);
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private Flyway flyway;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  @Order(1)
  void demoUserCanLogInWithTheDocumentedCredentials() throws Exception {
    login(DEMO_PASSWORD, 200);
  }

  @Test
  @Order(2)
  void readinessIsUpWithoutSmtp() throws Exception {
    mockMvc
        .perform(get("/actuator/health/readiness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }

  @Test
  @Order(3)
  void forgotPasswordLogsAUsableResetLinkInsteadOfSendingMail(final CapturedOutput output)
      throws Exception {
    mockMvc
        .perform(
            post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\"}".formatted(DEMO_EMAIL)))
        .andExpect(status().isOk());

    final Matcher matcher = RESET_LINK.matcher(output.getOut());
    assertThat(matcher.find()).as("reset link must be logged").isTrue();

    mockMvc
        .perform(
            post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"token\": \"%s\", \"newPassword\": \"AnotherPassword123!\"}"
                        .formatted(matcher.group(1))))
        .andExpect(status().isOk());

    login("AnotherPassword123!", 200);
  }

  @Test
  @Order(4)
  void migratingAgainKeepsASingleDemoUserAndItsChangedPassword() throws Exception {
    flyway.migrate();

    assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users", Integer.class)).isOne();
    login("AnotherPassword123!", 200);
  }

  private void login(final String password, final int expectedStatus) throws Exception {
    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(DEMO_EMAIL, password)))
        .andExpect(status().is(expectedStatus));
  }
}
