package com.bookhub.gateway;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

/** Verifies the aggregated Swagger UI and that each service document reaches its own service. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GatewayApiDocsTests {

  private static final DisposableServer IDENTITY = startDownstreamStub("identity");
  private static final DisposableServer CATALOG = startDownstreamStub("catalog");
  private static final DisposableServer LIBRARY = startDownstreamStub("library");

  @DynamicPropertySource
  static void registerGatewayRoutes(final DynamicPropertyRegistry registry) {
    registry.add("IDENTITY_SERVICE_URL", () -> "http://localhost:" + IDENTITY.port());
    registry.add("CATALOG_SERVICE_URL", () -> "http://localhost:" + CATALOG.port());
    registry.add("LIBRARY_SERVICE_URL", () -> "http://localhost:" + LIBRARY.port());
  }

  @AfterAll
  static void stopStubServers() {
    IDENTITY.disposeNow();
    CATALOG.disposeNow();
    LIBRARY.disposeNow();
  }

  @Autowired private WebTestClient webTestClient;

  @ParameterizedTest
  @ValueSource(strings = {"identity", "catalog", "library"})
  void shouldForwardServiceDocumentToItsOwnService(final String service) {
    webTestClient
        .get()
        .uri("/v3/api-docs/" + service)
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody(String.class)
        .isEqualTo(service + " /v3/api-docs");
  }

  @Test
  void shouldListEveryServiceInTheAggregatedSwaggerUi() {
    webTestClient
        .get()
        .uri("/v3/api-docs/swagger-config")
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody()
        .jsonPath("$.urls.length()")
        .isEqualTo(3)
        .jsonPath("$.urls[?(@.url == '/v3/api-docs/identity')]")
        .exists()
        .jsonPath("$.urls[?(@.url == '/v3/api-docs/catalog')]")
        .exists()
        .jsonPath("$.urls[?(@.url == '/v3/api-docs/library')]")
        .exists();
  }

  @Test
  void shouldServeSwaggerUi() {
    webTestClient.get().uri("/swagger-ui.html").exchange().expectStatus().is3xxRedirection();
    webTestClient.get().uri("/webjars/swagger-ui/index.html").exchange().expectStatus().isOk();
  }

  private static DisposableServer startDownstreamStub(final String serviceName) {
    return HttpServer.create()
        .port(0)
        .route(
            routes ->
                routes.route(
                    request -> true,
                    (request, response) ->
                        response.sendString(Mono.just(serviceName + " " + request.uri()))))
        .bindNow();
  }
}
