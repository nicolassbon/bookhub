package com.bookhub.identity.support;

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
public abstract class PostgreSqlIntegrationTest extends RedisIntegrationTest {

  @Autowired private IdentityDatabaseCleaner identityDatabaseCleaner;

  @DynamicPropertySource
  static void configureDataSource(final DynamicPropertyRegistry registry) {
    SharedPostgreSql.useDatabase(registry, "integration");
    configureRedis(registry);
  }

  @BeforeEach
  void cleanDatabase() {
    identityDatabaseCleaner.clean();
  }
}
