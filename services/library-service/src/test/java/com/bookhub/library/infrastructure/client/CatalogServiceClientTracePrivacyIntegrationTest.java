package com.bookhub.library.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

class CatalogServiceClientTracePrivacyIntegrationTest extends CatalogTraceIntegrationTest {

  private static final String SENSITIVE_SERVICE_TOKEN = "sensitive-service-token-should-not-leak";

  @Autowired private CatalogServiceClient catalogServiceClient;
  @Autowired private TracePrivacySpanExporter tracePrivacySpanExporter;
  @Autowired private OpenTelemetry openTelemetry;

  @ParameterizedTest
  @ValueSource(
      strings = {SENSITIVE_SERVICE_TOKEN, "another-sensitive-service-token-should-not-leak"})
  void shouldExcludeSensitiveServiceTokenFromExportedSpansAndLogMetadata(
      final String sensitiveServiceToken) {
    when(serviceTokenProvider.getServiceToken()).thenReturn(sensitiveServiceToken);
    final Logger rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    final ListAppender<ILoggingEvent> logAppender = new ListAppender<>();
    rootLogger.addAppender(logAppender);
    logAppender.start();

    try {
      catalogServiceClient.findBookById(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    } finally {
      logAppender.stop();
      rootLogger.detachAppender(logAppender);
    }

    assertThat(openTelemetry).isInstanceOf(OpenTelemetrySdk.class);
    ((OpenTelemetrySdk) openTelemetry)
        .getSdkTracerProvider()
        .forceFlush()
        .join(5, TimeUnit.SECONDS);

    assertThat(receivedHeader("Authorization")).isEqualTo("Bearer " + sensitiveServiceToken);
    assertThat(tracePrivacySpanExporter.exportedSpans()).isNotEmpty();
    assertThat(tracePrivacySpanExporter.exportedSpanAttributes())
        .doesNotContain(sensitiveServiceToken);
    assertThat(logData(logAppender.list)).doesNotContain(sensitiveServiceToken);
  }

  private List<String> logData(final List<ILoggingEvent> loggingEvents) {
    return loggingEvents.stream()
        .flatMap(
            event ->
                java.util.stream.Stream.concat(
                    java.util.stream.Stream.of(event.getFormattedMessage()),
                    event.getMDCPropertyMap().entrySet().stream()
                        .flatMap(
                            entry -> java.util.stream.Stream.of(entry.getKey(), entry.getValue()))))
        .toList();
  }
}
