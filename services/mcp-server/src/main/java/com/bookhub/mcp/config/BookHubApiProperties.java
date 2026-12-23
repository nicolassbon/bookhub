package com.bookhub.mcp.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where BookHub answers and the account whose library the tools use. */
@ConfigurationProperties(prefix = "bookhub.api")
public record BookHubApiProperties(
    String url, String email, String password, Duration connectTimeout, Duration readTimeout) {

  public BookHubApiProperties {
    if (isBlank(email) || isBlank(password)) {
      throw new IllegalStateException("BOOKHUB_EMAIL and BOOKHUB_PASSWORD are required");
    }
  }

  private static boolean isBlank(final String value) {
    return value == null || value.isBlank();
  }

  @Override
  public String toString() {
    return "BookHubApiProperties[url=" + url + ", account=***]";
  }
}
