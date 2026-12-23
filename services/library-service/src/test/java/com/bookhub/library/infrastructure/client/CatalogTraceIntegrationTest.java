package com.bookhub.library.infrastructure.client;

import com.bookhub.library.support.PostgreSqlIntegrationTest;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Catalog stub and context shared by the tracing tests. The stub lives as long as the cached
 * context that points at it, so no test class may stop it.
 */
@Import(TracePrivacyTestConfiguration.class)
abstract class CatalogTraceIntegrationTest extends PostgreSqlIntegrationTest {

  private static final AtomicReference<Headers> RECEIVED_HEADERS = new AtomicReference<>();
  private static final HttpServer CATALOG_STUB = startCatalogStub();

  @MockitoBean protected ServiceTokenProvider serviceTokenProvider;

  @DynamicPropertySource
  static void configureCatalogService(final DynamicPropertyRegistry registry) {
    registry.add(
        "catalog.service.base-url",
        () -> "http://localhost:" + CATALOG_STUB.getAddress().getPort());
  }

  protected static String receivedHeader(final String name) {
    return RECEIVED_HEADERS.get().getFirst(name);
  }

  private static HttpServer startCatalogStub() {
    try {
      final HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
      server.createContext(
          "/api/v1/internal/books/",
          exchange -> {
            RECEIVED_HEADERS.set(exchange.getRequestHeaders());
            final byte[] response =
                """
                {"bookId":"00000000-0000-0000-0000-000000000001","title":"Traceable Book","pageCount":300}
                """
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
          });
      server.start();
      return server;
    } catch (final IOException exception) {
      throw new IllegalStateException("Unable to start the catalog trace stub", exception);
    }
  }
}
