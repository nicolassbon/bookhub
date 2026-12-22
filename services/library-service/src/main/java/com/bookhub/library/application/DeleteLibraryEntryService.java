package com.bookhub.library.application;

import com.bookhub.library.application.error.LibraryEntryNotFoundException;
import com.bookhub.library.application.error.LibraryEntryOwnershipException;
import com.bookhub.library.domain.UserBook;
import com.bookhub.library.domain.UserBookRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeleteLibraryEntryService {

  private final UserBookRepository userBookRepository;
  private final YearlyGoalProgressService yearlyGoalProgressService;

  @Transactional
  public void execute(final UUID userId, final UUID entryId) {
    final UserBook userBook =
        userBookRepository
            .findById(entryId)
            .orElseThrow(
                () -> new LibraryEntryNotFoundException("Library entry not found: " + entryId));

    if (!userBook.isOwnedBy(userId)) {
      throw new LibraryEntryOwnershipException("User " + userId + " does not own entry " + entryId);
    }

    log.info("Deleting library entry entryId={} userId={}", entryId, userId);
    userBookRepository.deleteById(entryId);
    if (userBook.getFinishedAt() != null) {
      yearlyGoalProgressService.recalculate(userId, userBook.getFinishedAt());
    }
  }
}
