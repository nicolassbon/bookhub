package com.bookhub.library.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public abstract class PostgreSqlIntegrationTest {

  @Autowired private LibraryDatabaseCleaner libraryDatabaseCleaner;

  @DynamicPropertySource
  static void configureDataSource(final DynamicPropertyRegistry registry) {
    SharedPostgreSql.useDatabase(registry, "integration");
    // Tests empty this directory, so its location must never come from the environment.
    registry.add("library.files.directory", () -> "target/test-book-files");
  }

  @BeforeEach
  void cleanDatabase() {
    libraryDatabaseCleaner.clean();
  }
}
