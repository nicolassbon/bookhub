package com.bookhub.library.infrastructure.storage;

import com.bookhub.library.application.BookFileDiscarded;
import com.bookhub.library.application.BookFileStored;
import com.bookhub.library.domain.BookFileStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Keeps the stored bytes in step with the outcome of the database transaction. */
@Component
@RequiredArgsConstructor
public class BookFileCleanup {

  private final BookFileStorage bookFileStorage;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onDiscarded(final BookFileDiscarded event) {
    bookFileStorage.delete(event.storageKey());
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
  public void onStoreRolledBack(final BookFileStored event) {
    bookFileStorage.delete(event.storageKey());
  }
}
