package com.bookhub.mcp;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.patch;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

import com.bookhub.mcp.infrastructure.BookHubSession;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Drives the server with the protocol's own Java client, which belongs to no AI vendor. */
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {
      "management.server.port=0",
      "mcp-access.token=" + McpServerIntegrationTest.ACCESS_TOKEN,
      "bookhub.api.email=reader@bookhub.local",
      "bookhub.api.password=ReaderPassword123!",
      "bookhub.api.read-timeout=3s"
    })
@ExtendWith(OutputCaptureExtension.class)
class McpServerIntegrationTest {

  static final String ACCESS_TOKEN = "0123456789abcdef0123456789abcdef";

  private static final String BOOK_ID = "3f1b8a52-6c0e-4a7d-9a3b-0d4f3c1e2a11";
  private static final String ENTRY_ID = "7a2c9d10-1b5e-4f3a-8c6d-2e9b7f4a5c22";
  private static final Set<String> READ_TOOLS =
      Set.of("search_books", "get_book", "list_library", "library_summary", "yearly_goal");
  private static final Set<String> WRITE_TOOLS =
      Set.of("add_book", "change_reading_state", "update_progress");
  private static final WireMockServer BOOKHUB = startBookHub();

  @LocalServerPort private int port;
  @LocalManagementPort private int managementPort;
  @Autowired private BookHubSession session;

  private McpSyncClient client;

  private static WireMockServer startBookHub() {
    final WireMockServer server = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    server.start();
    return server;
  }

  @DynamicPropertySource
  static void bookHubUrl(final DynamicPropertyRegistry registry) {
    registry.add("bookhub.api.url", BOOKHUB::baseUrl);
  }

  @AfterAll
  static void stopBookHub() {
    BOOKHUB.stop();
  }

  @BeforeEach
  void connect() {
    BOOKHUB.resetAll();
    session.invalidate("jwt-1");
    session.invalidate("jwt-2");
    stubLogin("jwt-1", 3600);
    client =
        McpClient.sync(
                HttpClientStreamableHttpTransport.builder("http://localhost:" + port)
                    .customizeRequest(
                        request -> request.header("Authorization", "Bearer " + ACCESS_TOKEN))
                    .build())
            .build();
    client.initialize();
  }

  @AfterEach
  void disconnect() {
    client.close();
  }

  @Test
  void shouldOfferReadAndWriteToolsButNoneThatDeletes() {
    final Map<String, Tool> tools =
        client.listTools().tools().stream().collect(Collectors.toMap(Tool::name, tool -> tool));

    assertThat(tools.keySet()).containsAll(READ_TOOLS).containsAll(WRITE_TOOLS).hasSize(8);
    READ_TOOLS.forEach(
        name -> assertThat(tools.get(name).annotations().readOnlyHint()).as(name).isTrue());
    WRITE_TOOLS.forEach(
        name -> assertThat(tools.get(name).annotations().readOnlyHint()).as(name).isFalse());
  }

  /** Clients differ in the JSON Schema they accept, so parameters stay within the common part. */
  @Test
  void shouldDescribeParametersWithPlainSchemasOnly() {
    for (final Tool tool : client.listTools().tools()) {
      assertThat(tool.description()).as(tool.name()).isNotBlank();
      assertThat(tool.inputSchema().type()).isEqualTo("object");
      assertThat(tool.inputSchema().defs()).isNullOrEmpty();
      tool.inputSchema()
          .properties()
          .forEach(
              (name, value) -> {
                final Map<?, ?> schema = (Map<?, ?>) value;
                assertThat(schema.get("type")).as(name).isIn("string", "integer");
                assertThat(schema.get("description")).as(name).isNotNull();
                assertThat(schema.keySet().stream().map(String::valueOf))
                    .as(name)
                    .isSubsetOf("type", "description", "enum", "format");
                assertThat(schema.get("format")).as(name).isIn(null, "int32");
              });
    }
  }

  @Test
  void shouldSearchBooksWithTheReadersSession() {
    BOOKHUB.stubFor(
        get(urlPathEqualTo("/api/v1/books"))
            .willReturn(
                okJson(
                    """
                    [{"id":"%s","title":"Código limpio","authorName":"Robert C. Martin"}]
                    """
                        .formatted(BOOK_ID))));

    final CallToolResult result = call("search_books", Map.of("query", "código & más", "limit", 5));

    assertThat(result.isError()).isFalse();
    assertThat(text(result)).contains(BOOK_ID, "Código limpio", "Robert C. Martin");
    BOOKHUB.verify(
        getRequestedFor(urlPathEqualTo("/api/v1/books"))
            .withQueryParam("q", equalTo("código & más"))
            .withQueryParam("limit", equalTo("5"))
            .withHeader("Authorization", equalTo("Bearer jwt-1")));
    BOOKHUB.verify(
        postRequestedFor(urlPathEqualTo("/api/v1/auth/login"))
            .withRequestBody(
                equalToJson(
                    """
                    {"email":"reader@bookhub.local","password":"ReaderPassword123!"}
                    """)));
  }

  @Test
  void shouldGetOneBook() {
    BOOKHUB.stubFor(
        get(urlPathEqualTo("/api/v1/books/" + BOOK_ID))
            .willReturn(
                okJson(
                    """
                    {"id":"%s","title":"Código limpio","isbn13":"9788441532106","publishedYear":2012}
                    """
                        .formatted(BOOK_ID))));

    assertThat(text(call("get_book", Map.of("bookId", BOOK_ID)))).contains("9788441532106", "2012");
  }

  @Test
  void shouldListTheLibraryFilteredByStateAndYear() {
    BOOKHUB.stubFor(
        get(urlPathEqualTo("/api/v1/library/me/books"))
            .willReturn(okJson("[" + entryJson("READ", 464, 100) + "]")));

    final CallToolResult result =
        call("list_library", Map.of("state", "READ", "finishedYear", 2026));

    assertThat(text(result)).contains(ENTRY_ID, BOOK_ID, "Código limpio", "READ", "464");
    BOOKHUB.verify(
        getRequestedFor(urlPathEqualTo("/api/v1/library/me/books"))
            .withQueryParam("state", equalTo("READ"))
            .withQueryParam("finishedYear", equalTo("2026")));
  }

  @Test
  void shouldListTheWholeLibraryWithoutFilters() {
    BOOKHUB.stubFor(get(urlPathEqualTo("/api/v1/library/me/books")).willReturn(okJson("[]")));

    assertThat(call("list_library", Map.of()).isError()).isFalse();

    BOOKHUB.verify(
        getRequestedFor(urlPathEqualTo("/api/v1/library/me/books"))
            .withoutQueryParam("state")
            .withoutQueryParam("finishedYear"));
  }

  @Test
  void shouldSummarizeTheLibraryAndTheYearlyGoal() {
    BOOKHUB.stubFor(
        get(urlPathEqualTo("/api/v1/library/me"))
            .willReturn(okJson("{\"total\":16,\"wantToRead\":5,\"reading\":3,\"read\":8}")));
    BOOKHUB.stubFor(
        get(urlPathEqualTo("/api/v1/goals/yearly"))
            .willReturn(
                okJson(
                    """
                    {"year":2026,"targetBooks":24,"completedBooks":8,"status":"IN_PROGRESS",
                     "progressPercentage":33}
                    """)));

    assertThat(text(call("library_summary", Map.of()))).contains("16", "\"read\":8");
    assertThat(text(call("yearly_goal", Map.of("year", 2026)))).contains("24", "33");
    BOOKHUB.verify(
        getRequestedFor(urlPathEqualTo("/api/v1/goals/yearly"))
            .withQueryParam("year", equalTo("2026")));
  }

  @Test
  void shouldAddABook() {
    BOOKHUB.stubFor(
        post(urlPathEqualTo("/api/v1/library/books"))
            .willReturn(okJson(entryJson("READING", 0, 0)).withStatus(201)));

    assertThat(text(call("add_book", Map.of("bookId", BOOK_ID, "state", "READING"))))
        .contains(ENTRY_ID);

    BOOKHUB.verify(
        postRequestedFor(urlPathEqualTo("/api/v1/library/books"))
            .withRequestBody(
                equalToJson(
                    "{\"bookId\":\"%s\",\"initialState\":\"READING\"}".formatted(BOOK_ID))));
  }

  @Test
  void shouldChangeTheReadingState() {
    BOOKHUB.stubFor(
        patch(urlPathEqualTo("/api/v1/library/books/" + ENTRY_ID + "/state"))
            .willReturn(okJson(entryJson("READ", 464, 100))));

    assertThat(text(call("change_reading_state", Map.of("entryId", ENTRY_ID, "state", "READ"))))
        .contains("READ", "464");

    BOOKHUB.verify(
        patchRequestedFor(urlPathEqualTo("/api/v1/library/books/" + ENTRY_ID + "/state"))
            .withRequestBody(equalToJson("{\"state\":\"READ\"}")));
  }

  @Test
  void shouldUpdateProgress() {
    BOOKHUB.stubFor(
        patch(urlPathEqualTo("/api/v1/library/books/" + ENTRY_ID + "/progress"))
            .willReturn(
                okJson(
                    """
                    {"entryId":"%s","pagesRead":120,"completionPercentage":25,
                     "readingState":"READING"}
                    """
                        .formatted(ENTRY_ID))));

    assertThat(text(call("update_progress", Map.of("entryId", ENTRY_ID, "pagesRead", 120))))
        .contains("120", "25", "READING");

    BOOKHUB.verify(
        patchRequestedFor(urlPathEqualTo("/api/v1/library/books/" + ENTRY_ID + "/progress"))
            .withRequestBody(equalToJson("{\"pagesRead\":120}")));
  }

  @Test
  void shouldTellTheClientWhyBookHubRefused() {
    BOOKHUB.stubFor(
        post(urlPathEqualTo("/api/v1/library/books"))
            .willReturn(
                okJson(
                        """
                        {"status":409,"code":"DUPLICATE","message":"Book is already in your library"}
                        """)
                    .withStatus(409)));

    final CallToolResult result = call("add_book", Map.of("bookId", BOOK_ID));

    assertThat(result.isError()).isTrue();
    assertThat(text(result)).contains("Book is already in your library");
  }

  @Test
  void shouldRejectAnInvalidIdWithoutCallingBookHub() {
    final CallToolResult result =
        call("change_reading_state", Map.of("entryId", "../me", "state", "READ"));

    assertThat(result.isError()).isTrue();
    assertThat(text(result)).contains("entryId");
    BOOKHUB.verify(0, anyRequestedFor(anyUrl()));
  }

  @Test
  void shouldSignInOnceAndReuseTheSession() {
    BOOKHUB.stubFor(get(urlPathEqualTo("/api/v1/library/me/books")).willReturn(okJson("[]")));

    call("list_library", Map.of());
    call("list_library", Map.of());

    BOOKHUB.verify(1, postRequestedFor(urlPathEqualTo("/api/v1/auth/login")));
  }

  @Test
  void shouldSignInAgainWhenTheSessionIsAboutToExpire() {
    stubLogin("jwt-1", 5);
    BOOKHUB.stubFor(get(urlPathEqualTo("/api/v1/library/me/books")).willReturn(okJson("[]")));

    call("list_library", Map.of());
    call("list_library", Map.of());

    BOOKHUB.verify(2, postRequestedFor(urlPathEqualTo("/api/v1/auth/login")));
  }

  @Test
  void shouldRenewARefusedSessionAndRepeatTheCallOnce() {
    BOOKHUB.stubFor(
        post(urlPathEqualTo("/api/v1/auth/login"))
            .inScenario("renewal")
            .whenScenarioStateIs(Scenario.STARTED)
            .willReturn(loginJson("jwt-1", 3600))
            .willSetStateTo("renewed"));
    BOOKHUB.stubFor(
        post(urlPathEqualTo("/api/v1/auth/login"))
            .inScenario("renewal")
            .whenScenarioStateIs("renewed")
            .willReturn(loginJson("jwt-2", 3600)));
    BOOKHUB.stubFor(
        get(urlPathEqualTo("/api/v1/library/me/books"))
            .withHeader("Authorization", equalTo("Bearer jwt-1"))
            .willReturn(aResponse().withStatus(401)));
    BOOKHUB.stubFor(
        get(urlPathEqualTo("/api/v1/library/me/books"))
            .withHeader("Authorization", equalTo("Bearer jwt-2"))
            .willReturn(okJson("[" + entryJson("READING", 10, 2) + "]")));

    final CallToolResult result = call("list_library", Map.of());

    assertThat(result.isError()).isFalse();
    assertThat(text(result)).contains(ENTRY_ID);
  }

  @Test
  void shouldExplainARejectedAccountWithoutLeakingIt() {
    BOOKHUB.stubFor(
        post(urlPathEqualTo("/api/v1/auth/login")).willReturn(aResponse().withStatus(401)));

    final CallToolResult result = call("library_summary", Map.of());

    assertThat(result.isError()).isTrue();
    assertThat(text(result))
        .contains("BookHub rejected the configured account")
        .doesNotContain("reader@bookhub.local", "ReaderPassword123!");
  }

  @Test
  void shouldHideServerFailureDetails() {
    BOOKHUB.stubFor(
        get(urlPathMatching("/api/v1/.*"))
            .willReturn(
                okJson("{\"message\":\"jdbc:postgresql://library-db failed\"}").withStatus(500)));

    final CallToolResult result = call("library_summary", Map.of());

    assertThat(result.isError()).isTrue();
    assertThat(text(result)).contains("BookHub is having problems").doesNotContain("jdbc");
  }

  @Test
  void shouldWarnThatAChangeMayHaveBeenSavedWhenBookHubDoesNotAnswer() {
    BOOKHUB.stubFor(
        patch(urlPathMatching("/api/v1/library/books/.*"))
            .willReturn(aResponse().withFixedDelay(5000).withStatus(200)));

    final CallToolResult result =
        call("update_progress", Map.of("entryId", ENTRY_ID, "pagesRead", 120));

    assertThat(result.isError()).isTrue();
    assertThat(text(result)).contains("may have been saved");
    BOOKHUB.verify(1, patchRequestedFor(urlPathMatching("/api/v1/library/books/.*")));
  }

  @Test
  void shouldNameTheMissingArgumentWithoutCallingBookHub() {
    final CallToolResult noPages = call("update_progress", Map.of("entryId", ENTRY_ID));
    final CallToolResult noState = call("change_reading_state", Map.of("entryId", ENTRY_ID));

    assertThat(noPages.isError()).isTrue();
    assertThat(text(noPages)).contains("pagesRead is required").doesNotContain("java.lang");
    assertThat(noState.isError()).isTrue();
    assertThat(text(noState)).contains("state is required");
    BOOKHUB.verify(0, anyRequestedFor(anyUrl()));
  }

  @Test
  void shouldWarnThatAChangeMayHaveBeenSavedWhenBookHubFails() {
    BOOKHUB.stubFor(
        patch(urlPathMatching("/api/v1/library/books/.*")).willReturn(aResponse().withStatus(502)));

    final CallToolResult result =
        call("update_progress", Map.of("entryId", ENTRY_ID, "pagesRead", 120));

    assertThat(result.isError()).isTrue();
    assertThat(text(result)).contains("may have been saved");
  }

  @Test
  void shouldNotReportAnEmptyAnswerAsSuccess() {
    BOOKHUB.stubFor(
        get(urlPathEqualTo("/api/v1/library/me"))
            .willReturn(aResponse().withStatus(302).withHeader("Location", "/elsewhere")));

    assertThat(call("library_summary", Map.of()).isError()).isTrue();
  }

  @Test
  void shouldKeepTheAccountOutOfDebugLogs(final CapturedOutput output) {
    BOOKHUB.stubFor(get(urlPathEqualTo("/api/v1/library/me/books")).willReturn(okJson("[]")));
    final LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());
    logging.setLogLevel("org.springframework.web", LogLevel.DEBUG);
    try {
      call("list_library", Map.of());
    } finally {
      logging.setLogLevel("org.springframework.web", null);
    }

    assertThat(output.getAll())
        .contains("Writing [LoginRequest")
        .doesNotContain("reader@bookhub.local", "ReaderPassword123!", "jwt-1");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "Bearer",
        "Bearer wrong",
        "Basic " + ACCESS_TOKEN,
        "Bearer " + ACCESS_TOKEN + "0"
      })
  void shouldCloseTheEndpointWithoutTheExactToken(final String authorization) throws Exception {
    final HttpResponse<String> response = postInitialize(authorization);

    assertThat(response.statusCode()).isEqualTo(401);
    assertThat(response.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");
  }

  @Test
  void shouldKeepHealthAndMetricsOffThePublicPort() throws Exception {
    assertThat(getStatus(port, "/actuator/health")).isEqualTo(401);
    assertThat(getStatus(port, "/actuator/prometheus")).isEqualTo(401);
    assertThat(getStatus(managementPort, "/actuator/health/readiness")).isEqualTo(200);
  }

  private CallToolResult call(final String tool, final Map<String, Object> arguments) {
    return client.callTool(new CallToolRequest(tool, arguments));
  }

  private static String text(final CallToolResult result) {
    return result.content().stream()
        .filter(TextContent.class::isInstance)
        .map(content -> ((TextContent) content).text())
        .collect(Collectors.joining("\n"));
  }

  private HttpResponse<String> postInitialize(final String authorization) throws Exception {
    final HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/mcp"))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .POST(
                HttpRequest.BodyPublishers.ofString(
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"));
    if (!authorization.isEmpty()) {
      request.header("Authorization", authorization);
    }
    try (HttpClient http = HttpClient.newHttpClient()) {
      return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
  }

  private static int getStatus(final int port, final String path) throws Exception {
    try (HttpClient http = HttpClient.newHttpClient()) {
      return http.send(
              HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
              HttpResponse.BodyHandlers.discarding())
          .statusCode();
    }
  }

  private static void stubLogin(final String token, final long expiresIn) {
    BOOKHUB.stubFor(
        post(urlPathEqualTo("/api/v1/auth/login")).willReturn(loginJson(token, expiresIn)));
  }

  private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder loginJson(
      final String token, final long expiresIn) {
    return okJson("{\"accessToken\":\"%s\",\"expiresIn\":%d}".formatted(token, expiresIn));
  }

  private static String entryJson(final String state, final int pagesRead, final int percentage) {
    return """
        {"entryId":"%s","userId":"u","bookId":"%s",
         "book":{"title":"Código limpio","coverUrl":null,"pageCount":464},
         "state":"%s","progress":{"pagesRead":%d,"percentage":%d},
         "startedAt":null,"finishedAt":null,"addedAt":"2026-01-02T03:04:05Z"}
        """
        .formatted(ENTRY_ID, BOOK_ID, state, pagesRead, percentage);
  }
}
