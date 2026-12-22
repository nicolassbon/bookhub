package com.bookhub.catalog.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface JpaBookRepository extends JpaRepository<BookEntity, UUID> {

  Optional<BookEntity> findBySourceReference(String sourceReference);

  Page<BookEntity> findAllBySource(String source, Pageable pageable);

  long countBySource(String source);

  List<BookEntity> findAllBySourceReferenceIn(Collection<String> sourceReferences);

  /**
   * Matches books that contain every word of the query. Exact titles come first, then titles that
   * start with the query, then titles that contain it, and the most popular first within each.
   */
  @Query(
      value =
          """
            SELECT b.*
            FROM books b
            CROSS JOIN (SELECT catalog_normalize(:query) AS text) q
            WHERE (
                SELECT bool_and(position(word IN b.search_text) > 0)
                FROM unnest(string_to_array(q.text, ' ')) AS word
            )
            ORDER BY
                CASE
                    WHEN q.text IN (
                        catalog_normalize(b.title), catalog_normalize(b.original_title)) THEN 0
                    WHEN starts_with(catalog_normalize(b.title), q.text)
                        OR starts_with(catalog_normalize(b.original_title), q.text) THEN 1
                    WHEN position(q.text IN b.search_text) > 0 THEN 2
                    ELSE 3
                END,
                b.popularity DESC,
                b.title,
                b.id
            LIMIT :candidateLimit
            """,
      nativeQuery = true)
  List<BookEntity> searchByQuery(String query, int candidateLimit);

  @Modifying
  @Query(
      value =
          """
            INSERT INTO books (
                id, title, author_name, isbn13, source_reference, source,
                cover_url, published_year, page_count, created_at, updated_at
            )
            VALUES (
                :#{#book.id}, :#{#book.title}, :#{#book.authorName}, :#{#book.isbn13},
                :#{#book.sourceReference}, :#{#book.source}, :#{#book.coverUrl},
                CAST(:#{#book.publishedYear} AS INTEGER), CAST(:#{#book.pageCount} AS INTEGER),
                now(), now()
            )
            ON CONFLICT (source_reference) DO NOTHING
            """,
      nativeQuery = true)
  void insertIfAbsent(BookEntity book);
}
