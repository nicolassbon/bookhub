#!/usr/bin/env python3
"""Builds the curated catalog migration from Open Library.

Usage: python3 scripts/catalog/build_catalog.py [--cache DIR]

Every response is cached, so an interrupted run continues where it stopped. Delete the cache
directory to refresh the data. Only the Python standard library is needed.
"""

import argparse
import json
import re
import time
import unicodedata
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RESOURCES = ROOT / "services/catalog-service/src/main/resources/db"
BOOK_LIST = Path(__file__).with_name("software-books.txt")
DEMO_SEED = RESOURCES / "demo/afterMigrate__demo_seed.sql"
OUTPUT = RESOURCES / "catalog/R__curated_catalog.sql"

SEARCH_URL = "https://openlibrary.org/search.json?"
WORK_FIELDS = (
    "key,title,author_name,first_publish_year,number_of_pages_median,cover_i,"
    "readinglog_count,language,subject"
)
EDITION_FIELDS = ",".join(
    f"editions.{name}" for name in ("key", "title", "language", "isbn", "cover_i", "publisher")
)
FIELDS = f"{WORK_FIELDS},editions,{EDITION_FIELDS}"
# Open Library allows one request per second to clients that do not identify themselves.
SECONDS_BETWEEN_REQUESTS = 1.1
PAGE_SIZE = 100

SPANISH_BOOKS = 4500
ENGLISH_ONLY_BOOKS = 800
SPANISH_PAGES = 80
ENGLISH_PAGES = 15

COMPUTING = (
    'subject:(computers OR "computer programming" OR "computer software"'
    ' OR "programming languages" OR informática OR programación)'
)
# Publisher and the minimum number of readers that keeps outdated manuals out.
ENGLISH_PUBLISHERS = {
    "O'Reilly Media": 15,
    "Manning": 8,
    "Pragmatic Bookshelf": 5,
    "No Starch Press": 10,
    "Addison-Wesley": 15,
    "Apress": 10,
    "Packt": 10,
}
SPANISH_PUBLISHERS = ["Anaya Multimedia", "Marcombo", "Ra-Ma", "Alfaomega", "Pearson Educación"]
MIN_SPANISH_READERS = 4
# Works whose Open Library titles are wrong.
TITLE_CORRECTIONS = {
    "La mà esquerra de la foscor": "La mano izquierda de la oscuridad",
    "The Linux progamming interface": "The Linux Programming Interface",
}
SPANISH_WORDS = set("el la los las lo de del y en un una con por para su al que se no es".split())
ENGLISH_WORDS = set("the of and in to a an with for my is on at from how you your".split())
EXCLUDED_SUBJECTS = ("erotic", "pornograph")


def fetch(cache_file, **params):
    if cache_file.exists():
        return json.loads(cache_file.read_text())
    url = SEARCH_URL + urllib.parse.urlencode({"fields": FIELDS, **params})
    request = urllib.request.Request(url, headers={"User-Agent": "catalog-builder/1.0"})
    for attempt in range(1, 5):
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                docs = json.load(response)["docs"]
            break
        except (OSError, ValueError, KeyError) as error:
            print(f"retrying {cache_file.name}: {error}")
            time.sleep(5 * attempt)
    else:
        raise SystemExit(f"Open Library did not answer {url}")
    partial = cache_file.with_suffix(".partial")
    partial.write_text(json.dumps(docs))
    partial.replace(cache_file)
    time.sleep(SECONDS_BETWEEN_REQUESTS)
    return docs


def fetch_pages(cache, name, query, pages, language="es"):
    docs = []
    for page in range(1, pages + 1):
        found = fetch(
            cache / f"{name}_{page}.json",
            q=query, sort="readinglog", limit=PAGE_SIZE, page=page, lang=language,
        )
        docs += found
        if len(found) < PAGE_SIZE:
            break
    return docs


def normalize(text):
    plain = unicodedata.normalize("NFKD", text or "").encode("ascii", "ignore").decode()
    return " ".join(re.findall(r"[a-z0-9+#]+", plain.lower()))


def slug(text):
    return normalize(text).replace(" ", "-")


def main_title(title):
    """Drops the bilingual half of a title and series names in parentheses."""
    short = re.split(r"\s+/\s*|\s*/\s+| \(", unicodedata.normalize("NFC", title).strip())[0]
    short = " ".join(short.split()).strip(" ,;:=")
    if short.isupper() and len(short) > 5 and "/" not in short:
        short = short.capitalize()
    return TITLE_CORRECTIONS.get(short, short)


def looks_english(title):
    words = set(normalize(title).split())
    return len(words & ENGLISH_WORDS) > len(words & SPANISH_WORDS)


def without_subtitle(title):
    return re.split(r"\s+[-–—]\s+|\s*: ", title or "")[0]


def surname(doc):
    return (normalize((doc.get("author_name") or [""])[0]).split() or [""])[-1]


def isbn13(values):
    for value in values or []:
        digits = value.replace("-", "").upper()
        if re.fullmatch(r"97[89]\d{10}", digits):
            return digits
    for value in values or []:
        digits = value.replace("-", "").upper()
        if re.fullmatch(r"\d{9}[\dX]", digits):
            body = "978" + digits[:9]
            total = sum(int(digit) * (3 if index % 2 else 1) for index, digit in enumerate(body))
            return body + str(-total % 10)
    return None


def edition_in(language, doc):
    """The edition in that language (None for unknown), unless it is bilingual, because its title may be in either language."""
    for edition in (doc.get("editions") or {}).get("docs", []):
        languages = [language] if language else None
        if edition.get("language") == languages and edition.get("title"):
            return edition
    return None


def spanish_edition(doc):
    return edition_in("spa", doc)


def to_book(doc, edition=None, spanish_title=None):
    edition = edition or {}
    original = main_title(doc["title"])
    title = spanish_title or (main_title(edition["title"]) if edition.get("title") else original)
    first, _, second = title.partition("/")
    same_book = comparable(second)[:2] == comparable(original)[:2] or looks_english(second)
    if first and second and same_book:
        title = first.strip()
    if edition.get("language") == ["spa"] and not spanish_title and looks_english(title):
        # The edition is catalogued under the English title, so the work may have the Spanish one.
        title, original = original, title
    cover = edition.get("cover_i") or doc.get("cover_i")
    return {
        "reference": doc["key"].removeprefix("/works/"),
        "title": (title or original)[:255],
        "original_title": original[:255] if normalize(original) != normalize(title) else None,
        "author": unicodedata.normalize("NFC", doc["author_name"][0])[:255],
        "isbn13": isbn13(edition.get("isbn")),
        "cover_url": f"https://covers.openlibrary.org/b/id/{cover}-L.jpg" if cover else None,
        "year": doc.get("first_publish_year"),
        "pages": doc.get("number_of_pages_median"),
        "popularity": doc.get("readinglog_count") or 0,
        "surname": surname(doc),
    }


def is_usable(doc):
    subjects = " ".join(doc.get("subject") or []).lower()
    return (
        doc.get("title")
        and doc.get("author_name")
        and re.fullmatch(r"/works/OL\d+W", doc["key"])
        and not any(word in subjects for word in EXCLUDED_SUBJECTS)
    )


def read_book_list():
    for line in BOOK_LIST.read_text().splitlines():
        if line.strip() and not line.startswith("#"):
            title, author, *spanish = (part.strip() for part in line.split("|"))
            yield title, author, spanish[0] if spanish else None


def comparable(title):
    words = normalize(re.sub(r"['’]", "", title).replace("&", " and ")).split()
    return words[1:] if words[:1] == ["the"] else words


def title_matches(wanted, title):
    """Accepts a different subtitle, a missing one, and small differences in spelling."""
    found = comparable(title)
    full, short = comparable(wanted), comparable(without_subtitle(wanted))
    return found[: len(full)] == full or "".join(found) in ("".join(full), "".join(short))


def find_software_book(cache, title, author, spanish):
    def search(text):
        clean = re.sub(r'[":?!]', " ", text)
        docs = fetch(
            cache / f"software_{slug(text)[:80]}_{slug(author)}.json",
            q=f'title:"{clean}" author:"{author}"', limit=6, lang="es", sort="readinglog",
        )
        return [doc for doc in docs if is_usable(doc)]

    found = search(title)
    works = [doc for doc in found if title_matches(title, doc["title"])]
    # Without its own work, the book may still be an edition of a work with another title.
    work = max(works, key=lambda doc: doc.get("readinglog_count") or 0, default=None)

    spanish_match = None
    for doc in (search(spanish) + found) if spanish else []:
        # Many Spanish editions have no language, but then the known title identifies them.
        edition = spanish_edition(doc) or edition_in(None, doc)
        if edition and title_matches(spanish, edition["title"]):
            spanish_match = (doc, edition)
            break

    if spanish_match:
        doc, edition = spanish_match
        book = to_book(work or doc, edition, spanish_title=spanish)
        book["original_title"] = title if normalize(title) != normalize(spanish) else None
        return book
    if work:
        book = to_book(work, edition_in("eng", work))
        book["title"], book["original_title"] = title, None
        return book
    return None


def software_books(cache):
    missing = []
    for title, author, spanish in read_book_list():
        book = find_software_book(cache, title, author, spanish)
        if book:
            yield book
        else:
            missing.append(f"{title} ({author})")
    print(f"not found in Open Library: {len(missing)}: {'; '.join(missing)}")


def publisher_books(cache):
    for publisher in SPANISH_PUBLISHERS:
        query = f'publisher:"{publisher}" {COMPUTING} language:spa'
        for doc in fetch_pages(cache, f"tech_{slug(publisher)}", query, 2):
            edition = spanish_edition(doc)
            if is_usable(doc) and edition and doc.get("readinglog_count", 0) >= MIN_SPANISH_READERS:
                yield to_book(doc, edition)
    for publisher, readers in ENGLISH_PUBLISHERS.items():
        query = f'publisher:"{publisher}" {COMPUTING} readinglog_count:[{readers} TO *]'
        for doc in fetch_pages(cache, f"tech_{slug(publisher)}", query, 2):
            if is_usable(doc) and {"eng", "spa"} & set(doc.get("language") or []):
                yield to_book(doc, spanish_edition(doc))


def general_books(cache):
    spanish = fetch_pages(cache, "spa", "language:spa readinglog_count:[20 TO *]", SPANISH_PAGES)
    english = fetch_pages(
        cache, "eng", "language:eng -language:spa readinglog_count:[100 TO *]", ENGLISH_PAGES, "en"
    )
    return (
        [to_book(doc, spanish_edition(doc)) for doc in spanish if is_usable(doc) and spanish_edition(doc)],
        [to_book(doc, edition_in("eng", doc)) for doc in english if is_usable(doc) and edition_in("eng", doc)],
    )


class Catalog:
    """Keeps one record per book: neither the work nor its title and author may repeat.

    A title with a subtitle is also a repeat when the same author's title without it is already in.
    """

    def __init__(self):
        self.books = []
        self.seen = set()

    def add(self, book):
        titles = {normalize(book["title"]), normalize(book["original_title"])} - {""}
        keys = {(title, book["surname"]) for title in titles} | {book["reference"]}
        short_keys = {
            (normalize(without_subtitle(title)), book["surname"])
            for title in (book["title"], book["original_title"])
        }
        if not normalize(book["title"]) or (keys | short_keys) & self.seen:
            return False
        self.seen |= keys
        self.books.append(book)
        return True

    def add_up_to(self, books, limit):
        added = 0
        for book in books:
            if added == limit:
                break
            added += self.add(book)
        return added


def demo_books():
    """Maps the demo seed's works to their fixed ids, which other services reference."""
    row = re.compile(r"\('([0-9a-f-]{36})', '((?:[^']|'')+)', '((?:[^']|'')+)', [^,]+, '(OL\d+W)'")
    return {
        reference: (book_id, title.replace("''", "'"), author.replace("''", "'"))
        for book_id, title, author, reference in row.findall(DEMO_SEED.read_text())
    }


def use_demo_works(books, demo):
    """Points a book at the demo's work when Open Library has several works for it."""
    by_title = {
        (normalize(title), normalize(author).split()[-1]): reference
        for reference, (_, title, author) in demo.items()
    }
    references = {book["reference"] for book in books}
    for book in books:
        if book["reference"] in demo:
            continue
        for title in (book["title"], book["original_title"]):
            reference = by_title.get((normalize(title), book["surname"]))
            if reference and reference not in references:
                references.add(reference)
                book["reference"] = reference


def sql_value(value):
    if value is None:
        return "NULL"
    if isinstance(value, int):
        return str(value)
    return "'" + value.replace("'", "''") + "'"


def write_migration(books, demo):
    columns = (
        "id, title, original_title, author_name, isbn13, source_reference, source,\n"
        "    cover_url, published_year, page_count, popularity, created_at, updated_at"
    )
    lines = [
        "-- Generated by scripts/catalog/build_catalog.py from Open Library data. Do not edit.",
        "-- Flyway runs this file again when it changes. Books already stored keep their id.",
    ]
    for start in range(0, len(books), 1000):
        lines.append(f"\nINSERT INTO books (\n    {columns}\n)\nVALUES")
        rows = []
        for book in books[start : start + 1000]:
            reference = book["reference"]
            book_id = demo[reference][0] if reference in demo else str(
                uuid.uuid5(uuid.NAMESPACE_URL, f"https://openlibrary.org/works/{reference}")
            )
            values = [
                book_id, book["title"], book["original_title"], book["author"], book["isbn13"],
                reference, "OPEN_LIBRARY", book["cover_url"], book["year"], book["pages"],
                book["popularity"],
            ]
            rows.append("    (" + ", ".join(map(sql_value, values)) + ", now(), now())")
        lines.append(",\n".join(rows))
        lines.append(
            "ON CONFLICT (source_reference) DO UPDATE SET\n"
            "    title = EXCLUDED.title,\n"
            "    original_title = EXCLUDED.original_title,\n"
            "    author_name = EXCLUDED.author_name,\n"
            "    isbn13 = COALESCE(EXCLUDED.isbn13, books.isbn13),\n"
            "    cover_url = COALESCE(EXCLUDED.cover_url, books.cover_url),\n"
            "    published_year = COALESCE(EXCLUDED.published_year, books.published_year),\n"
            "    page_count = COALESCE(EXCLUDED.page_count, books.page_count),\n"
            "    popularity = EXCLUDED.popularity,\n"
            "    updated_at = now();"
        )
    OUTPUT.parent.mkdir(exist_ok=True)
    OUTPUT.write_text("\n".join(lines) + "\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--cache", type=Path, default=Path.home() / ".cache/bookhub-catalog")
    cache = parser.parse_args().cache
    cache.mkdir(parents=True, exist_ok=True)

    demo = demo_books()
    catalog = Catalog()
    spanish, english = general_books(cache)
    counts = {
        "software list": catalog.add_up_to(software_books(cache), None),
        "technical publishers": catalog.add_up_to(publisher_books(cache), None),
        "general, Spanish": catalog.add_up_to(spanish, SPANISH_BOOKS),
        "general, English only": catalog.add_up_to(english, ENGLISH_ONLY_BOOKS),
    }
    use_demo_works(catalog.books, demo)
    write_migration(catalog.books, demo)
    print(counts, "total:", len(catalog.books))


if __name__ == "__main__":
    main()
