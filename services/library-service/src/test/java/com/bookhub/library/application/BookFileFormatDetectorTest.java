package com.bookhub.library.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookhub.library.domain.BookFileFormat;
import com.bookhub.library.support.TestBookFiles;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BookFileFormatDetectorTest {

  @Test
  void recognizesPdfEvenWithLeadingBytes() throws IOException {
    assertThat(detect("%PDF-1.4".getBytes(StandardCharsets.US_ASCII))).contains(BookFileFormat.PDF);
    assertThat(detect("\n\n%PDF-1.4".getBytes(StandardCharsets.US_ASCII)))
        .contains(BookFileFormat.PDF);
  }

  @Test
  void recognizesStandardAndRepackedEpubs() throws IOException {
    assertThat(detect(TestBookFiles.epub())).contains(BookFileFormat.EPUB);
    assertThat(detect(TestBookFiles.zipWith("META-INF/container.xml")))
        .contains(BookFileFormat.EPUB);
  }

  @Test
  void rejectsOtherContent() throws IOException {
    assertThat(detect(TestBookFiles.zipWith("word/document.xml"))).isEmpty();
    assertThat(detect("<html></html>".getBytes(StandardCharsets.UTF_8))).isEmpty();
    assertThat(detect("PK\3\4 broken".getBytes(StandardCharsets.UTF_8))).isEmpty();
    assertThat(detect(new byte[0])).isEmpty();
  }

  private Optional<BookFileFormat> detect(final byte[] content) throws IOException {
    return BookFileFormatDetector.detect(new ByteArrayInputStream(content));
  }
}
