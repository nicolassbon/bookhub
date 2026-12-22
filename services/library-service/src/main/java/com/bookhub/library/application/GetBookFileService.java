package com.bookhub.library.application;

import com.bookhub.library.application.error.BookFileNotFoundException;
import com.bookhub.library.domain.BookFile;
import com.bookhub.library.domain.BookFileRepository;
import com.bookhub.library.domain.BookFileStorage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetBookFileService {

  private final OwnedLibraryEntries ownedLibraryEntries;
  private final BookFileRepository bookFileRepository;
  private final BookFileStorage bookFileStorage;

  @Transactional(readOnly = true)
  public List<BookFile> forUser(final UUID userId) {
    return bookFileRepository.findByUserId(userId);
  }

  @Transactional(readOnly = true)
  public BookFile forEntry(final UUID userId, final UUID entryId) {
    ownedLibraryEntries.get(userId, entryId);
    return bookFileRepository.findByEntryId(entryId).orElseThrow(() -> notFound(entryId));
  }

  @Transactional(readOnly = true)
  public Content contentOf(final UUID userId, final UUID entryId) {
    final BookFile file = forEntry(userId, entryId);
    final Path path = bookFileStorage.locate(file.storageKey());
    if (!Files.isReadable(path)) {
      throw notFound(entryId);
    }
    return new Content(file, path);
  }

  private BookFileNotFoundException notFound(final UUID entryId) {
    return new BookFileNotFoundException("No file available for library entry: " + entryId);
  }

  public record Content(BookFile file, Path path) {}
}
