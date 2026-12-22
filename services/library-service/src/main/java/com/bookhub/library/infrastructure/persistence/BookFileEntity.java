package com.bookhub.library.infrastructure.persistence;

import com.bookhub.library.domain.BookFileFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "book_files")
@Getter
@Setter
@NoArgsConstructor
public class BookFileEntity {

  @Id
  @Column(name = "entry_id")
  private UUID entryId;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(name = "storage_key", nullable = false)
  private UUID storageKey;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private BookFileFormat format;

  @Column(name = "file_name", nullable = false)
  private String fileName;

  @Column(name = "size_bytes", nullable = false)
  private long sizeBytes;

  @Column(name = "uploaded_at", nullable = false)
  private Instant uploadedAt;

  @Column(name = "reading_location", length = 2000)
  private String readingLocation;

  @Column(name = "reading_fraction")
  private Double readingFraction;

  @Column(name = "position_updated_at")
  private Instant positionUpdatedAt;

  @Override
  public boolean equals(final Object o) {
    if (this == o) return true;
    if (!(o instanceof BookFileEntity that)) return false;
    return entryId != null && Objects.equals(entryId, that.entryId);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(entryId);
  }
}
