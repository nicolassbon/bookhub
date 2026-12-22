package com.bookhub.library.application;

import com.bookhub.library.application.error.BookFileNotFoundException;
import com.bookhub.library.domain.BookFile;
import com.bookhub.library.domain.BookFileRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeleteBookFileService {

  private final OwnedLibraryEntries ownedLibraryEntries;
  private final BookFileRepository bookFileRepository;
  private final ApplicationEventPublisher events;

  @Transactional
  public void execute(final UUID userId, final UUID entryId) {
    ownedLibraryEntries.getForUpdate(userId, entryId);
    final BookFile file =
        bookFileRepository
            .findByEntryId(entryId)
            .orElseThrow(
                () ->
                    new BookFileNotFoundException(
                        "No file available for library entry: " + entryId));
    bookFileRepository.deleteByEntryId(entryId);
    events.publishEvent(new BookFileDiscarded(file.storageKey()));
  }
}
