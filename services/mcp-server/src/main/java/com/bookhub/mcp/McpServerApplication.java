package com.bookhub.mcp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class McpServerApplication {

  public static void main(final String[] args) {
    SpringApplication.run(McpServerApplication.class, args);
  }
}
