package com.bookhub.catalog.infrastructure.persistence;

import com.bookhub.catalog.domain.Book;
import com.bookhub.catalog.domain.BookRepository;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class BookPersistenceRepositoryAdapter implements BookRepository {

  private final JpaBookRepository jpaBookRepository;
  private final BookEntityMapper bookEntityMapper;

  public BookPersistenceRepositoryAdapter(
      final JpaBookRepository jpaBookRepository, final BookEntityMapper bookEntityMapper) {
    this.jpaBookRepository = jpaBookRepository;
    this.bookEntityMapper = bookEntityMapper;
  }

  @Override
  public Book save(final Book book) {
    final BookEntity saved = jpaBookRepository.saveAndFlush(bookEntityMapper.toEntity(book));
    return bookEntityMapper.toDomain(saved);
  }

  @Override
  @Transactional
  public List<Book> saveAllIfAbsent(final List<Book> books) {
    final Map<String, BookEntity> newBooks = new LinkedHashMap<>();
    for (final Book book : books) {
      final BookEntity entity = bookEntityMapper.toEntity(book);
      if (entity.getId() == null) {
        entity.setId(UUID.randomUUID());
      }
      newBooks.putIfAbsent(entity.getSourceReference(), entity);
    }

    // Concurrent searches can import the same books. A fixed insert order prevents deadlocks.
    newBooks.values().stream()
        .sorted(Comparator.comparing(BookEntity::getSourceReference))
        .forEach(jpaBookRepository::insertIfAbsent);

    final Map<String, Book> stored =
        jpaBookRepository.findAllBySourceReferenceIn(newBooks.keySet()).stream()
            .map(bookEntityMapper::toDomain)
            .collect(Collectors.toMap(Book::getSourceReference, Function.identity()));
    return newBooks.keySet().stream().map(stored::get).toList();
  }

  @Override
  public Optional<Book> findBySourceReference(final String sourceReference) {
    return jpaBookRepository.findBySourceReference(sourceReference).map(bookEntityMapper::toDomain);
  }

  @Override
  public Optional<Book> findById(final UUID id) {
    return jpaBookRepository.findById(id).map(bookEntityMapper::toDomain);
  }

  @Override
  public List<Book> searchByQuery(final String query, final int candidateLimit) {
    return jpaBookRepository.searchByQuery(query, candidateLimit).stream()
        .map(bookEntityMapper::toDomain)
        .toList();
  }

  @Override
  public List<Book> findAll(final int page, final int size) {
    final PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
    return jpaBookRepository.findAll(pageable).getContent().stream()
        .map(bookEntityMapper::toDomain)
        .toList();
  }

  @Override
  public List<Book> findAll(final int page, final int size, final String source) {
    final PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
    return jpaBookRepository.findAllBySource(source, pageable).getContent().stream()
        .map(bookEntityMapper::toDomain)
        .toList();
  }

  @Override
  public long countAll() {
    return jpaBookRepository.count();
  }

  @Override
  public long countAll(final String source) {
    return jpaBookRepository.countBySource(source);
  }
}
