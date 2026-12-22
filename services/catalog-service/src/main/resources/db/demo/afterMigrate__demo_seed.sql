-- Demo seed: canonical books, with real Open Library work references.
-- Loaded only by the "demo" profile. Flyway runs this callback after every migrate and never
-- records it in the schema history, so the same database can still start without the profile.
-- Every statement must stay idempotent.

INSERT INTO books (
    id, title, author_name, isbn13, source_reference, source,
    cover_url, published_year, page_count, created_at, updated_at
)
SELECT
    seed.id::uuid, seed.title, seed.author_name, seed.isbn13, seed.source_reference, 'OPEN_LIBRARY',
    seed.cover_url, seed.published_year, seed.page_count, now(), now()
FROM (VALUES
    ('b0000000-0000-4000-8000-000000000001', 'Clean Code', 'Robert C. Martin', '9780136083252', 'OL17618370W', 'https://covers.openlibrary.org/b/id/8065615-L.jpg', 2008, 444),
    ('b0000000-0000-4000-8000-000000000002', 'Clean Architecture', 'Robert C. Martin', '9780134494326', 'OL19809141W', 'https://covers.openlibrary.org/b/id/8605114-L.jpg', 2017, 432),
    ('b0000000-0000-4000-8000-000000000003', 'The Pragmatic Programmer', 'Andrew Hunt', '9780135956915', 'OL5748544W', 'https://covers.openlibrary.org/b/id/10143650-L.jpg', 1999, 352),
    ('b0000000-0000-4000-8000-000000000004', 'Refactoring', 'Martin Fowler', '9780201485677', 'OL16551230W', 'https://covers.openlibrary.org/b/id/7087623-L.jpg', 1999, 431),
    ('b0000000-0000-4000-8000-000000000005', 'Domain-Driven Design', 'Eric Evans', '9780321125217', 'OL4464385W', 'https://covers.openlibrary.org/b/id/5548424-L.jpg', 2003, 529),
    ('b0000000-0000-4000-8000-000000000006', 'Designing Data-Intensive Applications', 'Martin Kleppmann', '9781449373320', 'OL19293745W', 'https://covers.openlibrary.org/b/id/8434671-L.jpg', 2017, 618),
    ('b0000000-0000-4000-8000-000000000007', 'Effective Java', 'Joshua Bloch', '9780201791204', 'OL6223299W', 'https://covers.openlibrary.org/b/id/1176573-L.jpg', 2001, 311),
    ('b0000000-0000-4000-8000-000000000008', 'Building Microservices', 'Sam Newman', '9781491950357', 'OL19547194W', 'https://covers.openlibrary.org/b/id/8513315-L.jpg', 2015, 265),
    ('b0000000-0000-4000-8000-000000000009', 'Release It!', 'Michael T. Nygard', '9780978739218', 'OL8848832W', 'https://covers.openlibrary.org/b/id/743624-L.jpg', 2007, 350),
    ('b0000000-0000-4000-8000-000000000010', 'The Phoenix Project', 'Gene Kim', '9781942788300', 'OL16806686W', 'https://covers.openlibrary.org/b/id/9151976-L.jpg', 2013, 345),
    ('b0000000-0000-4000-8000-000000000011', 'The Mythical Man-Month', 'Frederick P. Brooks', '9780201835953', 'OL3510570W', 'https://covers.openlibrary.org/b/id/6915361-L.jpg', 1974, 195),
    ('b0000000-0000-4000-8000-000000000012', 'Working Effectively with Legacy Code', 'Michael C. Feathers', '9780132931748', 'OL5742702W', 'https://covers.openlibrary.org/b/id/86561-L.jpg', 2004, 456),
    ('b0000000-0000-4000-8000-000000000013', 'The Hobbit', 'J.R.R. Tolkien', '9781620641132', 'OL27482W', 'https://covers.openlibrary.org/b/id/14627509-L.jpg', 1937, 310),
    ('b0000000-0000-4000-8000-000000000014', 'The Fellowship of the Ring', 'J.R.R. Tolkien', '9781461836148', 'OL27513W', 'https://covers.openlibrary.org/b/id/14627060-L.jpg', 1954, 492),
    ('b0000000-0000-4000-8000-000000000015', 'Dune', 'Frank Herbert', '9781402523601', 'OL893414W', 'https://covers.openlibrary.org/b/id/11481354-L.jpg', 1965, 604),
    ('b0000000-0000-4000-8000-000000000016', 'Neuromancer', 'William Gibson', '9780441569595', 'OL27258W', 'https://covers.openlibrary.org/b/id/283860-L.jpg', 1984, 317),
    ('b0000000-0000-4000-8000-000000000017', 'Foundation', 'Isaac Asimov', '9780380231683', 'OL46125W', 'https://covers.openlibrary.org/b/id/14612610-L.jpg', 1951, 240),
    ('b0000000-0000-4000-8000-000000000018', 'The Left Hand of Darkness', 'Ursula K. Le Guin', '9780441478057', 'OL59800W', 'https://covers.openlibrary.org/b/id/10618463-L.jpg', 1969, 304),
    ('b0000000-0000-4000-8000-000000000019', 'Fahrenheit 451', 'Ray Bradbury', '9780557076499', 'OL103123W', 'https://covers.openlibrary.org/b/id/12993656-L.jpg', 1953, 190),
    ('b0000000-0000-4000-8000-000000000020', 'Brave New World', 'Aldous Huxley', '9781721009428', 'OL64365W', 'https://covers.openlibrary.org/b/id/8231823-L.jpg', 1932, 237),
    ('b0000000-0000-4000-8000-000000000021', 'Nineteen Eighty-Four', 'George Orwell', NULL, 'OL1168083W', 'https://covers.openlibrary.org/b/id/9267242-L.jpg', 1949, 314),
    ('b0000000-0000-4000-8000-000000000022', 'The Hitchhiker''s Guide to the Galaxy', 'Douglas Adams', '9780886461041', 'OL2163649W', 'https://covers.openlibrary.org/b/id/12986869-L.jpg', 1979, 216),
    ('b0000000-0000-4000-8000-000000000023', 'Ficciones', 'Jorge Luis Borges', '9780802190734', 'OL110971W', 'https://covers.openlibrary.org/b/id/10832290-L.jpg', 1945, 196),
    ('b0000000-0000-4000-8000-000000000024', 'Rayuela', 'Julio Cortázar', '9781473572447', 'OL14860424W', 'https://covers.openlibrary.org/b/id/1047466-L.jpg', 1963, 633),
    ('b0000000-0000-4000-8000-000000000025', 'Cien años de soledad', 'Gabriel García Márquez', '9780679444657', 'OL274505W', 'https://covers.openlibrary.org/b/id/12627383-L.jpg', 1967, 432),
    ('b0000000-0000-4000-8000-000000000026', 'Pride and Prejudice', 'Jane Austen', '9781070523057', 'OL66554W', 'https://covers.openlibrary.org/b/id/14348537-L.jpg', 1813, 351),
    ('b0000000-0000-4000-8000-000000000027', 'Crime and Punishment', 'Fyodor Dostoevsky', NULL, 'OL166894W', 'https://covers.openlibrary.org/b/id/9411873-L.jpg', 1866, 520),
    ('b0000000-0000-4000-8000-000000000028', 'The Name of the Rose', 'Umberto Eco', NULL, 'OL8996439W', 'https://covers.openlibrary.org/b/id/8598263-L.jpg', 1980, 533),
    ('b0000000-0000-4000-8000-000000000029', 'Sapiens', 'Yuval Noah Harari', '9781473598140', 'OL17075811W', 'https://covers.openlibrary.org/b/id/8634250-L.jpg', 2011, 456),
    ('b0000000-0000-4000-8000-000000000030', 'Thinking, Fast and Slow', 'Daniel Kahneman', '9780141033570', 'OL15992072W', 'https://covers.openlibrary.org/b/id/13290711-L.jpg', 2011, 528)
) AS seed (id, title, author_name, isbn13, source_reference, cover_url, published_year, page_count)
ON CONFLICT DO NOTHING;
