package com.bookhub.library.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class TestBookFiles {

  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2024, 1, 1, 0, 0);

  private TestBookFiles() {}

  /** EPUB container as the specification asks for: the media type first and uncompressed. */
  public static byte[] epub() {
    final byte[] mimetype = "application/epub+zip".getBytes(StandardCharsets.US_ASCII);
    final CRC32 crc = new CRC32();
    crc.update(mimetype);
    final ZipEntry entry = new ZipEntry("mimetype");
    entry.setMethod(ZipEntry.STORED);
    entry.setSize(mimetype.length);
    entry.setCrc(crc.getValue());
    entry.setTimeLocal(FIXED_TIME);
    return zip(entry, mimetype);
  }

  public static byte[] zipWith(final String name) {
    return zip(new ZipEntry(name), name.getBytes(StandardCharsets.UTF_8));
  }

  private static byte[] zip(final ZipEntry entry, final byte[] content) {
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
      zip.putNextEntry(entry);
      zip.write(content);
      zip.closeEntry();
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
    return bytes.toByteArray();
  }
}
