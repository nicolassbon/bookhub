package com.bookhub.library.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CatalogServiceClientTracePropagationIntegrationTest extends CatalogTraceIntegrationTest {

  @Autowired private CatalogServiceClient catalogServiceClient;
  @Autowired private Tracer tracer;
  @Autowired private ObservationRegistry observationRegistry;

  @Test
  void shouldPropagateCurrentTraceContextToCatalogService() {
    when(serviceTokenProvider.getServiceToken()).thenReturn("service-token");
    final Observation observation =
        Observation.start("library.catalog.lookup", observationRegistry);

    try (Observation.Scope ignored = observation.openScope()) {
      final Span span = tracer.currentSpan();
      catalogServiceClient.findBookById(UUID.fromString("00000000-0000-0000-0000-000000000001"));

      assertThat(receivedHeader("traceparent"))
          .startsWith("00-" + span.context().traceId() + "-")
          .endsWith("-01")
          .hasSize(55);
    } finally {
      observation.stop();
    }
  }
}
