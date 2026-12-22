package com.bookhub.library.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookhub.library.application.BookFileDiscarded;
import com.bookhub.library.application.BookFileStored;
import com.bookhub.library.domain.BookFileStorage;
import com.bookhub.library.support.PostgreSqlIntegrationTest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

class BookFileCleanupIntegrationTest extends PostgreSqlIntegrationTest {

  @Autowired private BookFileStorage storage;
  @Autowired private ApplicationEventPublisher events;
  @Autowired private TransactionTemplate transaction;

  @Test
  void newBytesSurviveOnlyWhenTheTransactionCommits() throws IOException {
    final UUID committed = stored();
    final UUID rolledBack = stored();

    transaction.executeWithoutResult(status -> events.publishEvent(new BookFileStored(committed)));
    transaction.executeWithoutResult(
        status -> {
          events.publishEvent(new BookFileStored(rolledBack));
          status.setRollbackOnly();
        });

    assertThat(Files.exists(storage.locate(committed))).isTrue();
    assertThat(Files.exists(storage.locate(rolledBack))).isFalse();
  }

  @Test
  void discardedBytesSurviveWhenTheTransactionRollsBack() throws IOException {
    final UUID committed = stored();
    final UUID rolledBack = stored();

    transaction.executeWithoutResult(
        status -> events.publishEvent(new BookFileDiscarded(committed)));
    transaction.executeWithoutResult(
        status -> {
          events.publishEvent(new BookFileDiscarded(rolledBack));
          status.setRollbackOnly();
        });

    assertThat(Files.exists(storage.locate(committed))).isFalse();
    assertThat(Files.exists(storage.locate(rolledBack))).isTrue();
  }

  private UUID stored() throws IOException {
    final UUID key = UUID.randomUUID();
    storage.store(key, new ByteArrayInputStream(new byte[] {1, 2, 3}));
    return key;
  }
}
