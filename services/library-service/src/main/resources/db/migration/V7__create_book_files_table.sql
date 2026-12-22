-- One digital copy per library entry. The bytes live in the file storage under storage_key.
CREATE TABLE book_files (
    entry_id UUID PRIMARY KEY REFERENCES user_books(id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    storage_key UUID NOT NULL UNIQUE,
    format VARCHAR(10) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    size_bytes BIGINT NOT NULL,
    uploaded_at TIMESTAMPTZ NOT NULL,
    reading_location VARCHAR(2000),
    reading_fraction DOUBLE PRECISION,
    position_updated_at TIMESTAMPTZ,
    CONSTRAINT ck_book_files_format CHECK (format IN ('EPUB', 'PDF')),
    CONSTRAINT ck_book_files_size CHECK (size_bytes > 0),
    CONSTRAINT ck_book_files_fraction CHECK (reading_fraction BETWEEN 0 AND 1)
);

CREATE INDEX idx_book_files_user_id ON book_files(user_id);
