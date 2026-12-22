package com.bookhub.library.application;

import com.bookhub.library.application.error.LibraryEntryNotFoundException;
import com.bookhub.library.application.error.LibraryEntryOwnershipException;
import com.bookhub.library.domain.UserBook;
import com.bookhub.library.domain.UserBookRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Loads library entries for the user who owns them. */
@Component
@RequiredArgsConstructor
class OwnedLibraryEntries {

  private final UserBookRepository userBookRepository;

  UserBook get(final UUID userId, final UUID entryId) {
    return requireOwned(userId, entryId, userBookRepository.findById(entryId).orElse(null));
  }

  /** Holds the entry until the transaction ends, so changes to its file happen one at a time. */
  UserBook getForUpdate(final UUID userId, final UUID entryId) {
    return requireOwned(
        userId, entryId, userBookRepository.findByIdForUpdate(entryId).orElse(null));
  }

  private UserBook requireOwned(final UUID userId, final UUID entryId, final UserBook entry) {
    if (entry == null) {
      throw new LibraryEntryNotFoundException("Library entry not found: " + entryId);
    }
    if (!entry.isOwnedBy(userId)) {
      throw new LibraryEntryOwnershipException("User " + userId + " does not own entry " + entryId);
    }
    return entry;
  }
}
