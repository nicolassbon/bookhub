package com.bookhub.catalog.support;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The whole service against PostgreSQL and a stubbed Open Library. The stub lives as long as the
 * cached context that points at it, so no test class may stop it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public abstract class CatalogIntegrationTest {

  protected static final WireMockServer WIRE_MOCK_SERVER =
      new WireMockServer(WireMockConfiguration.options().dynamicPort());

  static {
    WIRE_MOCK_SERVER.start();
  }

  @Autowired private CircuitBreaker openLibraryCircuitBreaker;

  @DynamicPropertySource
  static void configureProperties(final DynamicPropertyRegistry registry) {
    SharedPostgreSql.useDatabase(registry, "integration");
    registry.add("spring.flyway.enabled", () -> true);
    registry.add("spring.flyway.locations", () -> "classpath:db/migration");
    registry.add("jwt.issuer", () -> "http://test-issuer");
    registry.add("jwt.audience", () -> "bookhub-client");
    registry.add("jwt.rsa.public-key", () -> TestRsaKeys.PUBLIC_2048);
    registry.add("catalog.providers.openlibrary.url", WIRE_MOCK_SERVER::baseUrl);
    registry.add("catalog.providers.openlibrary.circuit-breaker.minimum-number-of-calls", () -> 2);
    registry.add("catalog.providers.openlibrary.circuit-breaker.sliding-window-size", () -> 2);
    registry.add("catalog.providers.openlibrary.circuit-breaker.failure-rate-threshold", () -> 50);
    registry.add(
        "catalog.providers.openlibrary.circuit-breaker.wait-duration-open-state-ms", () -> 30000);
  }

  @AfterEach
  void resetSharedState() {
    WIRE_MOCK_SERVER.resetAll();
    openLibraryCircuitBreaker.reset();
  }
}
