# library-service

User library service for BookHub.

## Responsibilities

- add books to a user's library
- retrieve a user's library and owned entries
- retrieve a single owned library entry
- remove an owned library entry
- update reading state
- update reading progress
- keep one private EPUB or PDF per library entry, with its reading position
- manage yearly reading goals
- create and update user reviews
- retrieve reviews by catalog book
- retrieve user notifications and mark them as read
- admin review moderation and platform-wide metrics (requires `ROLE_ADMIN`)
- persist stable catalog snapshots for owned books

## HTTP API

### Library

- `POST /api/v1/library/books`
- `GET /api/v1/library/me`
- `GET /api/v1/library/me/books` — optional `state` and `finishedYear` filters
- `GET /api/v1/library/books/{entryId}`
- `DELETE /api/v1/library/books/{entryId}` — owner only
- `PATCH /api/v1/library/books/{entryId}/state`
- `PATCH /api/v1/library/books/{entryId}/progress`
- `GET /api/v1/library/me/files`
- `PUT`, `GET`, `DELETE /api/v1/library/books/{entryId}/file` — owner only
- `GET /api/v1/library/books/{entryId}/file/content`
- `PUT /api/v1/library/books/{entryId}/file/position`

### Goals

- `PUT /api/v1/goals/yearly`
- `GET /api/v1/goals/yearly`

### Reviews

- `POST /api/v1/reviews`
- `PATCH /api/v1/reviews/{reviewId}`
- `GET /api/v1/books/{bookId}/reviews`

### Notifications

- `GET /api/v1/notifications`
- `PATCH /api/v1/notifications/{id}/read`

### Admin (requires ROLE_ADMIN)

- `GET /api/v1/admin/reviews` — list reviews for moderation
- `PATCH /api/v1/admin/reviews/{reviewId}/status` — moderate a review (APPROVE/REJECT/FLAG)
- `GET /api/v1/admin/metrics/library` — platform-wide library and social metrics


## Configuration highlights

- Runs on port `8083` by default.
- Requires PostgreSQL connection settings via `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`.
- Requires JWT settings via `JWT_ISSUER`, `JWT_AUDIENCE`, and `JWT_RSA_PUBLIC_KEY`.
- Stores uploaded books in `LIBRARY_FILES_DIR` (default `~/.bookhub/book-files`; a named volume in Docker Compose). `LIBRARY_FILES_MAX_SIZE` sets the upload limit, `100MB` by default.
- Depends on `CATALOG_SERVICE_URL` for catalog enrichment and validation.
- Depends on `IDENTITY_SERVICE_URL` for service token acquisition.
- Requires `SERVICE_CLIENT_ID` and `SERVICE_CLIENT_SECRET` for authenticating to identity-service's service-token endpoint.

## API documentation

The OpenAPI 3 document is served at `/v3/api-docs` and aggregated by the gateway at `/swagger-ui.html`.

## Demo profile

Run with `SPRING_PROFILES_ACTIVE=local,demo`:

- Seeds the demo user with 16 library entries, a yearly goal, and 2 reviews.

The seed is an idempotent Flyway callback in `src/main/resources/db/demo/`. It runs after every migrate and is not recorded in the schema history.

## Persistence

Flyway migrations live in `src/main/resources/db/migration/` and currently include user books, book files, yearly goals, reviews, notifications, and PRD-alignment changes for the user-books model.

## Scope note

The implemented HTTP surface currently spans library entries, yearly goals, reviews, and notifications under `/api/v1/**` as listed above.

## Base package

`com.bookhub.library`
