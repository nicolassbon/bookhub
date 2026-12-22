package com.bookhub.library.infrastructure.persistence;

import com.bookhub.library.domain.BookFile;
import com.bookhub.library.domain.BookFileRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class BookFileRepositoryAdapter implements BookFileRepository {

  private final JpaBookFileRepository jpaRepository;
  private final BookFileEntityMapper mapper;

  @Override
  public BookFile save(final BookFile bookFile) {
    return mapper.toDomain(jpaRepository.save(mapper.toEntity(bookFile)));
  }

  @Override
  public Optional<BookFile> findByEntryId(final UUID entryId) {
    return jpaRepository.findById(entryId).map(mapper::toDomain);
  }

  @Override
  public List<BookFile> findByUserId(final UUID userId) {
    return jpaRepository.findByUserId(userId).stream().map(mapper::toDomain).toList();
  }

  @Override
  public void deleteByEntryId(final UUID entryId) {
    jpaRepository.deleteById(entryId);
  }
}
