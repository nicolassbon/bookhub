package com.bookhub.mcp.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Checked here instead of with Bean Validation, whose failure report prints the rejected value. */
@ConfigurationProperties(prefix = "mcp-access")
public record McpAccessProperties(String token) {

  private static final int MIN_TOKEN_LENGTH = 32;

  public McpAccessProperties {
    if (token == null || token.isBlank() || token.length() < MIN_TOKEN_LENGTH) {
      throw new IllegalStateException(
          "MCP_ACCESS_TOKEN must have at least " + MIN_TOKEN_LENGTH + " characters");
    }
  }

  @Override
  public String toString() {
    return "McpAccessProperties[token=***]";
  }
}
