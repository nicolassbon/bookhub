package com.bookhub.library.domain;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.UUID;

/** Holds the bytes of the uploaded books. */
public interface BookFileStorage {
  void store(UUID storageKey, InputStream content) throws IOException;

  Path locate(UUID storageKey);

  void delete(UUID storageKey);
}
