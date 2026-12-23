package com.bookhub.identity.support;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookhub.identity.IdentityServiceApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

class PostgreSqlSchemaDriftValidationIntegrationTest {

  @Test
  @DisplayName("Should fail fast on schema drift when ddl-auto validate is enabled")
  void shouldFailFastOnSchemaDriftWhenDdlAutoValidateIsEnabled() {
    final String url = SharedPostgreSql.url("drift");

    assertThatThrownBy(
            () ->
                new SpringApplicationBuilder(IdentityServiceApplication.class)
                    .web(WebApplicationType.NONE)
                    .profiles("test")
                    .run(
                        "--spring.datasource.url=" + url,
                        "--spring.datasource.username=" + SharedPostgreSql.username(),
                        "--spring.datasource.password=" + SharedPostgreSql.password(),
                        "--spring.flyway.url=" + url,
                        "--spring.flyway.user=" + SharedPostgreSql.username(),
                        "--spring.flyway.password=" + SharedPostgreSql.password(),
                        "--spring.flyway.locations=classpath:db/drift",
                        "--spring.jpa.hibernate.ddl-auto=validate")
                    .close())
        .hasStackTraceContaining("Schema-validation: missing table");
  }
}
