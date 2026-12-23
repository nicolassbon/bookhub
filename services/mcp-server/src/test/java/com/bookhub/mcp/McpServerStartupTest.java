package com.bookhub.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookhub.mcp.config.BookHubApiProperties;
import com.bookhub.mcp.config.McpAccessProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class McpServerStartupTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(PropertiesOnly.class)
          .withPropertyValues(
              "mcp-access.token=0123456789abcdef0123456789abcdef",
              "bookhub.api.url=http://localhost:8080",
              "bookhub.api.email=reader@bookhub.local",
              "bookhub.api.password=ReaderPassword123!",
              "bookhub.api.connect-timeout=2s",
              "bookhub.api.read-timeout=10s");

  @Test
  void shouldStartWithACompleteConfiguration() {
    runner.run(context -> assertThat(context).hasNotFailed());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "short-secret-value"})
  void shouldNotStartWithAMissingOrShortToken(final String token) {
    runner
        .withPropertyValues("mcp-access.token=" + token)
        .run(
            context ->
                assertThat(context)
                    .getFailure()
                    .hasStackTraceContaining("MCP_ACCESS_TOKEN must have at least 32 characters"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"bookhub.api.email=", "bookhub.api.password="})
  void shouldNotStartWithoutAnAccount(final String missing) {
    runner
        .withPropertyValues(missing)
        .run(
            context ->
                assertThat(context)
                    .getFailure()
                    .hasStackTraceContaining("BOOKHUB_EMAIL and BOOKHUB_PASSWORD are required"));
  }

  @EnableConfigurationProperties({McpAccessProperties.class, BookHubApiProperties.class})
  static class PropertiesOnly {}
}
