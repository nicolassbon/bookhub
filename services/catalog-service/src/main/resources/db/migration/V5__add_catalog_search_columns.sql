-- Search text without case, accents or punctuation, so "codigo limpio" finds "Código limpio".
CREATE EXTENSION IF NOT EXISTS unaccent;

-- unaccent() is only STABLE because its dictionary can be replaced. Naming the dictionary makes
-- the result fixed, which a generated column requires.
CREATE FUNCTION catalog_normalize(value TEXT) RETURNS TEXT
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
AS $$
    SELECT trim(regexp_replace(
        lower(public.unaccent('public.unaccent'::regdictionary, value)),
        '[^[:alnum:]+#]+', ' ', 'g'))
$$;

-- original_title is the other-language title, searched but not displayed.
ALTER TABLE books ADD COLUMN original_title VARCHAR(255);
ALTER TABLE books ADD COLUMN popularity INTEGER NOT NULL DEFAULT 0;
ALTER TABLE books ADD COLUMN search_text TEXT NOT NULL GENERATED ALWAYS AS (
    catalog_normalize(
        title || ' ' || COALESCE(original_title, '') || ' '
        || COALESCE(author_name, '') || ' ' || COALESCE(isbn13, ''))
) STORED;

-- The previous ILIKE search was their only reader.
DROP INDEX idx_books_title_trgm;
DROP INDEX idx_books_author_name_trgm;
