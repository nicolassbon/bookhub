package com.bookhub.library.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookhub.library.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class OpenApiDocsIntegrationTest extends PostgreSqlIntegrationTest {

  private static final String BOOKS = "$.paths['/api/v1/library/me/books'].get";

  @Autowired private MockMvc mockMvc;

  @Test
  void shouldPublishApiDocsWithoutAuthentication() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.info.title").value("BookHub Library API"))
        .andExpect(jsonPath("$.servers[0].url").value("/"))
        .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
        .andExpect(jsonPath("$.security[0].bearerAuth").exists())
        .andExpect(jsonPath("$.paths['/api/v1/library/books/{entryId}'].delete").exists())
        .andExpect(jsonPath(BOOKS + ".parameters.length()").value(2))
        .andExpect(jsonPath(BOOKS + ".parameters[?(@.name == 'finishedYear')]").exists());
  }

  @Test
  void shouldMarkOnlyPublicOperationsAsUnauthenticated() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(jsonPath("$.paths['/api/v1/books/{bookId}/reviews'].get.security").isEmpty())
        .andExpect(jsonPath(BOOKS + ".security").doesNotExist());
  }
}
