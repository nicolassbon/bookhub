package com.bookhub.library.infrastructure.storage;

import com.bookhub.library.domain.BookFileStorage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class FileSystemBookFileStorage implements BookFileStorage {

  private final Path directory;

  public FileSystemBookFileStorage(@Value("${library.files.directory}") final String directory) {
    this.directory = Path.of(directory).toAbsolutePath().normalize();
  }

  @Override
  public void store(final UUID storageKey, final InputStream content) throws IOException {
    Files.createDirectories(directory);
    Files.copy(content, locate(storageKey));
  }

  @Override
  public Path locate(final UUID storageKey) {
    return directory.resolve(storageKey.toString());
  }

  @Override
  public void delete(final UUID storageKey) {
    try {
      Files.deleteIfExists(locate(storageKey));
    } catch (IOException exception) {
      log.warn("Could not delete book file storageKey={}", storageKey, exception);
    }
  }
}
