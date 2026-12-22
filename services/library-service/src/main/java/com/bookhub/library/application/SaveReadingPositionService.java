package com.bookhub.library.application;

import com.bookhub.library.application.error.BookFileNotFoundException;
import com.bookhub.library.domain.BookFile;
import com.bookhub.library.domain.BookFileRepository;
import com.bookhub.library.domain.ReadingPosition;
import com.bookhub.library.domain.ReadingState;
import com.bookhub.library.domain.UserBook;
import com.bookhub.library.domain.UserBookRepository;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SaveReadingPositionService {

  private final OwnedLibraryEntries ownedLibraryEntries;
  private final BookFileRepository bookFileRepository;
  private final UserBookRepository userBookRepository;

  @Transactional
  public void execute(
      final UUID userId, final UUID entryId, final String location, final double fraction) {
    final UserBook entry = ownedLibraryEntries.getForUpdate(userId, entryId);
    final BookFile file =
        bookFileRepository
            .findByEntryId(entryId)
            .orElseThrow(
                () ->
                    new BookFileNotFoundException(
                        "No file available for library entry: " + entryId));
    bookFileRepository.save(
        file.withPosition(new ReadingPosition(location, fraction, Instant.now())));

    if (entry.getState() != ReadingState.READ) {
      moveProgress(entry, fraction);
    }
  }

  /** Follows the reader but leaves finishing the book to the user, who may only be skimming. */
  private void moveProgress(final UserBook entry, final double fraction) {
    final Integer pageCount = entry.getBook().pageCount();
    if (pageCount != null && pageCount > 0) {
      entry.updateProgress(Math.min((int) (fraction * pageCount), pageCount - 1));
    } else if (fraction > 0) {
      entry.updateState(ReadingState.READING);
    }
    userBookRepository.save(entry);
  }
}
