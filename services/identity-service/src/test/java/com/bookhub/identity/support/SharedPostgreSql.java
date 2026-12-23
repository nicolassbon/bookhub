package com.bookhub.identity.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The only PostgreSQL server of this module's tests. A test that needs data of its own asks for
 * another database in it instead of starting another container.
 */
public final class SharedPostgreSql {

  @SuppressWarnings("resource")
  private static final PostgreSQLContainer CONTAINER =
      new PostgreSQLContainer("postgres:16-alpine");

  private static final Map<String, String> URLS = new ConcurrentHashMap<>();

  static {
    CONTAINER.start();
  }

  private SharedPostgreSql() {}

  /** Points the data source and Flyway at the named database, created empty on its first use. */
  public static void useDatabase(final DynamicPropertyRegistry registry, final String name) {
    registry.add("spring.datasource.url", () -> url(name));
    registry.add("spring.datasource.username", CONTAINER::getUsername);
    registry.add("spring.datasource.password", CONTAINER::getPassword);
  }

  static String url(final String name) {
    return URLS.computeIfAbsent(name, SharedPostgreSql::createDatabase);
  }

  private static String createDatabase(final String name) {
    try (Connection connection =
            DriverManager.getConnection(
                CONTAINER.getJdbcUrl(), CONTAINER.getUsername(), CONTAINER.getPassword());
        Statement statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + name);
    } catch (final SQLException exception) {
      throw new IllegalStateException("Unable to create the test database " + name, exception);
    }
    return "jdbc:postgresql://%s:%d/%s"
        .formatted(
            CONTAINER.getHost(),
            CONTAINER.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT),
            name);
  }

  static String username() {
    return CONTAINER.getUsername();
  }

  static String password() {
    return CONTAINER.getPassword();
  }
}
