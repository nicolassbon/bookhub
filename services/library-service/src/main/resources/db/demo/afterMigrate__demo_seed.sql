-- Demo seed: library entries, yearly goal and reviews of the demo user.
-- Loaded only by the "demo" profile. Flyway runs this callback after every migrate and never
-- records it in the schema history, so the same database can still start without the profile.
-- Every statement must stay idempotent.
-- User and book ids, titles, covers and page counts mirror the identity-service and catalog-service
-- demo seeds.

-- Finished books: spread across the current UTC year, plus two from the previous year.
WITH seed_clock AS (
    SELECT date_trunc('year', now() AT TIME ZONE 'UTC') AT TIME ZONE 'UTC' AS year_start
)
INSERT INTO user_books (
    user_id, book_id, book_title, book_cover_url, book_page_count, state, pages_read, percentage,
    started_at, finished_at, added_at, last_progress_at
)
SELECT
    'd0000000-0000-4000-8000-000000000001', seed.book_id::uuid, seed.title, seed.cover_url, seed.page_count,
    'READ', seed.page_count, 100,
    seed.finished_at - interval '14 days', seed.finished_at,
    seed.finished_at - interval '21 days', seed.finished_at
FROM seed_clock CROSS JOIN LATERAL (VALUES
    ('b0000000-0000-4000-8000-000000000001', 'Clean Code', 'https://covers.openlibrary.org/b/id/8065615-L.jpg', 444, seed_clock.year_start + (now() - seed_clock.year_start) * 0.10),
    ('b0000000-0000-4000-8000-000000000013', 'The Hobbit', 'https://covers.openlibrary.org/b/id/14627509-L.jpg', 310, seed_clock.year_start + (now() - seed_clock.year_start) * 0.25),
    ('b0000000-0000-4000-8000-000000000003', 'The Pragmatic Programmer', 'https://covers.openlibrary.org/b/id/10143650-L.jpg', 352, seed_clock.year_start + (now() - seed_clock.year_start) * 0.40),
    ('b0000000-0000-4000-8000-000000000015', 'Dune', 'https://covers.openlibrary.org/b/id/11481354-L.jpg', 604, seed_clock.year_start + (now() - seed_clock.year_start) * 0.55),
    ('b0000000-0000-4000-8000-000000000007', 'Effective Java', 'https://covers.openlibrary.org/b/id/1176573-L.jpg', 311, seed_clock.year_start + (now() - seed_clock.year_start) * 0.70),
    ('b0000000-0000-4000-8000-000000000023', 'Ficciones', 'https://covers.openlibrary.org/b/id/10832290-L.jpg', 196, seed_clock.year_start + (now() - seed_clock.year_start) * 0.90),
    ('b0000000-0000-4000-8000-000000000002', 'Clean Architecture', 'https://covers.openlibrary.org/b/id/8605114-L.jpg', 432, seed_clock.year_start - interval '60 days'),
    ('b0000000-0000-4000-8000-000000000019', 'Fahrenheit 451', 'https://covers.openlibrary.org/b/id/12993656-L.jpg', 190, seed_clock.year_start - interval '150 days')
) AS seed (book_id, title, cover_url, page_count, finished_at)
ON CONFLICT DO NOTHING;

-- Books in progress.
INSERT INTO user_books (
    user_id, book_id, book_title, book_cover_url, book_page_count, state, pages_read, percentage,
    started_at, added_at, last_progress_at
)
SELECT
    'd0000000-0000-4000-8000-000000000001', seed.book_id::uuid, seed.title, seed.cover_url, seed.page_count,
    'READING', seed.pages_read, seed.pages_read * 100 / seed.page_count,
    seed.started_at, seed.started_at - interval '3 days', now() - interval '1 day'
FROM (VALUES
    ('b0000000-0000-4000-8000-000000000006', 'Designing Data-Intensive Applications', 'https://covers.openlibrary.org/b/id/8434671-L.jpg', 618, 240, now() - interval '20 days'),
    ('b0000000-0000-4000-8000-000000000024', 'Rayuela', 'https://covers.openlibrary.org/b/id/1047466-L.jpg', 633, 155, now() - interval '12 days'),
    ('b0000000-0000-4000-8000-000000000005', 'Domain-Driven Design', 'https://covers.openlibrary.org/b/id/5548424-L.jpg', 529, 80, now() - interval '5 days')
) AS seed (book_id, title, cover_url, page_count, pages_read, started_at)
ON CONFLICT DO NOTHING;

-- Reading list.
INSERT INTO user_books (
    user_id, book_id, book_title, book_cover_url, book_page_count, state, pages_read, percentage,
    added_at
)
SELECT
    'd0000000-0000-4000-8000-000000000001', seed.book_id::uuid, seed.title, seed.cover_url, seed.page_count,
    'WANT_TO_READ', 0, 0, now() - interval '2 days'
FROM (VALUES
    ('b0000000-0000-4000-8000-000000000008', 'Building Microservices', 'https://covers.openlibrary.org/b/id/8513315-L.jpg', 265),
    ('b0000000-0000-4000-8000-000000000009', 'Release It!', 'https://covers.openlibrary.org/b/id/743624-L.jpg', 350),
    ('b0000000-0000-4000-8000-000000000016', 'Neuromancer', 'https://covers.openlibrary.org/b/id/283860-L.jpg', 317),
    ('b0000000-0000-4000-8000-000000000018', 'The Left Hand of Darkness', 'https://covers.openlibrary.org/b/id/10618463-L.jpg', 304),
    ('b0000000-0000-4000-8000-000000000029', 'Sapiens', 'https://covers.openlibrary.org/b/id/8634250-L.jpg', 456)
) AS seed (book_id, title, cover_url, page_count)
ON CONFLICT DO NOTHING;

-- Yearly goal for the current UTC year; progress is derived from the finished books above.
INSERT INTO yearly_goals (user_id, year, target_books, completed_books)
SELECT
    'd0000000-0000-4000-8000-000000000001', seed_year.year, 12,
    (
        SELECT count(*)
        FROM user_books
        WHERE user_id = 'd0000000-0000-4000-8000-000000000001'
          AND EXTRACT(YEAR FROM finished_at AT TIME ZONE 'UTC') = seed_year.year
    )
FROM (SELECT EXTRACT(YEAR FROM now() AT TIME ZONE 'UTC')::int AS year) AS seed_year
ON CONFLICT (user_id, year) DO UPDATE SET
    completed_books = EXCLUDED.completed_books,
    status = CASE
        WHEN EXCLUDED.completed_books >= yearly_goals.target_books THEN 'ACHIEVED'
        ELSE 'IN_PROGRESS'
    END;

-- Reviews: only for finished books, as the API requires.
INSERT INTO reviews (user_id, book_id, rating, content)
SELECT entry.user_id, entry.book_id, seed.rating, seed.content
FROM (VALUES
    ('b0000000-0000-4000-8000-000000000001', 4, 'Still a great conversation starter about naming and small functions. Read it critically, not as a rulebook.'),
    ('b0000000-0000-4000-8000-000000000015', 5, 'Politics, ecology and religion woven into one unforgettable desert. Worth every page.')
) AS seed (book_id, rating, content)
JOIN user_books entry
  ON entry.book_id = seed.book_id::uuid
 AND entry.user_id = 'd0000000-0000-4000-8000-000000000001'
 AND entry.state = 'READ'
ON CONFLICT DO NOTHING;
