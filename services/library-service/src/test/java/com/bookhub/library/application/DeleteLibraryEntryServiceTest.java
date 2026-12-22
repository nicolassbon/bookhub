package com.bookhub.library.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bookhub.library.application.error.LibraryEntryNotFoundException;
import com.bookhub.library.application.error.LibraryEntryOwnershipException;
import com.bookhub.library.domain.BookFileRepository;
import com.bookhub.library.domain.BookSnapshot;
import com.bookhub.library.domain.ReadingState;
import com.bookhub.library.domain.UserBook;
import com.bookhub.library.domain.UserBookRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class DeleteLibraryEntryServiceTest {

  private static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID OTHER_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000009");
  private static final UUID ENTRY_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
  private static final UUID BOOK_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

  @Mock private UserBookRepository userBookRepository;
  @Mock private YearlyGoalProgressService yearlyGoalProgressService;

  @Mock private BookFileRepository bookFileRepository;
  @Mock private ApplicationEventPublisher events;
  @InjectMocks private DeleteLibraryEntryService service;

  @Test
  void shouldDeleteEntryOwnedByUser() {
    when(userBookRepository.findByIdForUpdate(ENTRY_ID)).thenReturn(Optional.of(ownedEntry()));

    service.execute(OWNER_ID, ENTRY_ID);

    verify(userBookRepository).deleteById(ENTRY_ID);
    verifyNoInteractions(yearlyGoalProgressService);
  }

  @Test
  void shouldRecalculateGoalAfterDeletingAFinishedEntry() {
    final UserBook entry = ownedEntry();
    entry.updateState(ReadingState.READ);
    when(userBookRepository.findByIdForUpdate(ENTRY_ID)).thenReturn(Optional.of(entry));

    service.execute(OWNER_ID, ENTRY_ID);

    final InOrder inOrder = inOrder(userBookRepository, yearlyGoalProgressService);
    inOrder.verify(userBookRepository).deleteById(ENTRY_ID);
    inOrder.verify(yearlyGoalProgressService).recalculate(OWNER_ID, entry.getFinishedAt());
  }

  @Test
  void shouldRejectDeletionByAnotherUser() {
    when(userBookRepository.findByIdForUpdate(ENTRY_ID)).thenReturn(Optional.of(ownedEntry()));

    assertThatThrownBy(() -> service.execute(OTHER_USER_ID, ENTRY_ID))
        .isInstanceOf(LibraryEntryOwnershipException.class);

    verify(userBookRepository, never()).deleteById(any());
  }

  @Test
  void shouldFailWhenEntryDoesNotExist() {
    when(userBookRepository.findByIdForUpdate(ENTRY_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(OWNER_ID, ENTRY_ID))
        .isInstanceOf(LibraryEntryNotFoundException.class);

    verify(userBookRepository, never()).deleteById(any());
  }

  private UserBook ownedEntry() {
    final UserBook entry =
        UserBook.create(
            OWNER_ID, BOOK_ID, ReadingState.READING, new BookSnapshot("Dune", null, 604));
    entry.setId(ENTRY_ID);
    return entry;
  }
}
