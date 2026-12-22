package com.bookhub.library.application;

import com.bookhub.library.application.error.BookFileStorageException;
import com.bookhub.library.application.error.UnsupportedBookFileException;
import com.bookhub.library.domain.BookFile;
import com.bookhub.library.domain.BookFileFormat;
import com.bookhub.library.domain.BookFileRepository;
import com.bookhub.library.domain.BookFileStorage;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UploadBookFileService {

  private static final int MAX_FILE_NAME_LENGTH = 255;

  private final OwnedLibraryEntries ownedLibraryEntries;
  private final BookFileRepository bookFileRepository;
  private final BookFileStorage bookFileStorage;
  private final ApplicationEventPublisher events;

  /** Attaches the file to the entry, replacing the previous one and its reading position. */
  @Transactional
  public BookFile execute(final UUID userId, final UUID entryId, final Upload upload) {
    ownedLibraryEntries.getForUpdate(userId, entryId);
    final BookFileFormat format = detectFormat(upload);
    final UUID storageKey = UUID.randomUUID();

    bookFileRepository
        .findByEntryId(entryId)
        .ifPresent(previous -> events.publishEvent(new BookFileDiscarded(previous.storageKey())));
    events.publishEvent(new BookFileStored(storageKey));
    store(storageKey, upload);

    log.info("Storing book file entryId={} userId={} format={}", entryId, userId, format);
    return bookFileRepository.save(
        BookFile.builder()
            .entryId(entryId)
            .userId(userId)
            .storageKey(storageKey)
            .format(format)
            .fileName(cleanName(upload.fileName(), format))
            .sizeBytes(upload.sizeBytes())
            .uploadedAt(Instant.now())
            .build());
  }

  private BookFileFormat detectFormat(final Upload upload) {
    try (InputStream content = upload.content().open()) {
      return BookFileFormatDetector.detect(content)
          .orElseThrow(
              () -> new UnsupportedBookFileException("Only EPUB and PDF files are supported"));
    } catch (IOException exception) {
      throw new BookFileStorageException("Could not read the uploaded file", exception);
    }
  }

  private void store(final UUID storageKey, final Upload upload) {
    try (InputStream content = upload.content().open()) {
      bookFileStorage.store(storageKey, content);
    } catch (IOException exception) {
      throw new BookFileStorageException("Could not store the uploaded file", exception);
    }
  }

  private String cleanName(final String original, final BookFileFormat format) {
    final String name =
        original == null
            ? ""
            : original
                .substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "")
                .strip();
    if (name.isEmpty()) {
      return "book." + format.name().toLowerCase(Locale.ROOT);
    }
    return name.length() <= MAX_FILE_NAME_LENGTH
        ? name
        : name.substring(name.length() - MAX_FILE_NAME_LENGTH);
  }

  public record Upload(String fileName, long sizeBytes, ContentSource content) {}

  /** Content that can be read more than once. */
  @FunctionalInterface
  public interface ContentSource {
    InputStream open() throws IOException;
  }
}
