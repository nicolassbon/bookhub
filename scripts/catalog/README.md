# Curated catalog

The catalog ships with a fixed set of books, so searches work without calling Open Library. `build_catalog.py` generates it from public Open Library data into `services/catalog-service/src/main/resources/db/catalog/R__curated_catalog.sql`.

## What it contains

Books are added in this order, and a book that is already in is skipped:

1. **Software**: the titles in `software-books.txt`.
2. **Technical publishers**: computing books from publishers such as O'Reilly, Manning, Anaya Multimedia, and Marcombo.
3. **General, in Spanish**: the 4,500 most read books with a Spanish edition.
4. **General, English only**: the 800 most read books without one.

A book with a Spanish edition is shown with its Spanish title and can also be found by its original title. A Spanish title from `software-books.txt` is used only when Open Library confirms that edition.

## Add or change books

1. Edit `software-books.txt`: `title | author surname | Spanish title (optional)`.
2. From the repository root, run `python3 scripts/catalog/build_catalog.py`.
3. Read the list of titles that were not found, and review the diff.
4. Restart `catalog-service`. Flyway loads the file again because its content changed.

Responses are cached in `~/.cache/bookhub-catalog`. The first run downloads everything at up to one request per second and can take more than half an hour. Delete the cache to refresh the data.

## Limits

- Removing a book from the list does not delete it from a database that already has it.
- Loading the file overwrites the title and author of its books, including changes made through the admin endpoints.
