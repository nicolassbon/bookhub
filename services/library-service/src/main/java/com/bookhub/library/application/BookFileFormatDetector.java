package com.bookhub.library.application;

import com.bookhub.library.domain.BookFileFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Recognizes a book by its content, because names and declared media types cannot be trusted. */
final class BookFileFormatDetector {

  private static final int HEADER_BYTES = 1024;
  private static final int MAX_INSPECTED_BYTES = 32 * 1024 * 1024;
  private static final String EPUB_START = "mimetypeapplication/epub+zip";
  private static final int EPUB_START_OFFSET = 30;

  private BookFileFormatDetector() {}

  static Optional<BookFileFormat> detect(final InputStream content) throws IOException {
    final byte[] bytes = content.readNBytes(HEADER_BYTES);
    final String header = new String(bytes, StandardCharsets.ISO_8859_1);
    if (header.contains("%PDF-")) {
      return Optional.of(BookFileFormat.PDF);
    }
    if (!header.startsWith("PK\3\4")) {
      return Optional.empty();
    }
    if (header.startsWith(EPUB_START, EPUB_START_OFFSET)
        || hasEpubContainer(new SequenceInputStream(new ByteArrayInputStream(bytes), content))) {
      return Optional.of(BookFileFormat.EPUB);
    }
    return Optional.empty();
  }

  /** Repacked EPUBs lose the leading media type but keep the container description. */
  private static boolean hasEpubContainer(final InputStream content) {
    final byte[] buffer = new byte[8192];
    long inspected = 0;
    try (ZipInputStream zip = new ZipInputStream(content)) {
      ZipEntry entry = zip.getNextEntry();
      while (entry != null) {
        if ("META-INF/container.xml".equals(entry.getName())) {
          return true;
        }
        int read = zip.read(buffer);
        while (read != -1) {
          inspected += read;
          if (inspected > MAX_INSPECTED_BYTES) {
            return false;
          }
          read = zip.read(buffer);
        }
        entry = zip.getNextEntry();
      }
    } catch (IOException | IllegalArgumentException damagedArchive) {
      return false;
    }
    return false;
  }
}
