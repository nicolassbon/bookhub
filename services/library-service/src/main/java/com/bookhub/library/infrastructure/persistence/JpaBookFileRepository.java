package com.bookhub.library.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaBookFileRepository extends JpaRepository<BookFileEntity, UUID> {
  List<BookFileEntity> findByUserId(UUID userId);
}
