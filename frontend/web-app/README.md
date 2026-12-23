# BookHub Web Application

Standalone, zoneless Angular application for the BookHub social reading platform.

## Technology Stack

- **Framework:** Angular (Zoneless Change Detection, Signals)
- **Language:** TypeScript
- **Styling:** Vanilla SCSS with curated CSS Custom Properties design system (`src/_tokens.scss`)
- **Testing:** Vitest & `@testing-library/angular`
- **Package Manager:** pnpm

## Architecture & File Naming Conventions

This application follows the official **Angular 2025/2026 Style Guide**:

- **Concise Naming:** Redundant suffixes like `.component` are omitted. Component files use `[name].ts`, `[name].html`, `[name].scss`, and `[name].spec.ts` (e.g., `login.ts`, `login.html`, `login.scss`, `login.spec.ts`).
- **Standalone Components:** All components, pipes, and directives are standalone.
- **Signal-based State:** Application state and session tokens use Angular Signals (`SessionStore`).
- **Lazy Loading:** All feature routes (`/login`, `/register`, `/catalog`, `/catalog/books/:id`, `/library`, `/library/:entryId/read`, `/profile`, `/notifications`) are lazy-loaded via standalone `loadComponent()`.

## Features

- **Auth & Session Management:** Form validation, JWT in-memory store, single-flight refresh token interceptor, and route guards (`authGuard`, `guestGuard`).
- **Catalog & Discovery:** Debounced search, pagination, book detail views, and community reviews.
- **Reading Library:** Tabbed shelf filtering (`TODOS`, `WANT_TO_READ`, `READING`, `READ`), percentage progress indicators, and page progress updates.
- **Book Reader:** EPUB and PDF upload per library entry, and a phone-first reader with table of contents, text or page size, light, sepia and dark themes, and resume. Each format has its own engine in `src/app/features/reader/engines` (foliate-js for EPUB, PDF.js for PDF), loaded on demand.
- **Installable and Offline:** The app can be installed from the browser. Books opened with a connection stay on the device, can be read without one, and send their reading position when it returns.
- **Engagement & Profile:** Yearly reading goals widget, public & authenticated reviews submission, profile display name updates, and notifications center.
- **Accessibility:** Keyboard skip link (`#main-content`), ARIA landmarks, status/alert live regions, and screen-reader utilities (`.sr-only`).

## Reader Security

An EPUB can contain scripts, and its pages are shown in frames that share the origin of the app. The Content Security Policy in `src/index.html` is what keeps those scripts from running, so do not relax `script-src` or allow `blob:` or inline scripts in it.

foliate-js has no stable releases. It is pinned to a commit in `package.json`; after moving the pin, check both formats in a browser.

## Offline Reading

- The service worker (`ngsw-config.json`) stores the app itself. It exists only in production builds, so `pnpm start` does not work offline. Browsers require HTTPS for it, except on `localhost`.
- `src/app/core/offline` keeps the opened books and their positions in IndexedDB. A position is sent only when it is newer than the one on the server, which dates each position when it receives it. With two devices reading offline at once, the first one to reconnect can therefore win over a later reading.
- Without a server the app continues as the last user of the device, without a token, and opens only the routes marked `offline`. A rejected refresh token still ends the session.
- Logging out deletes the books of the device, and so does the login of another user. An expired session keeps them stored until one of those happens.

## Available Scripts

Run from `frontend/web-app`:

```bash
pnpm install
pnpm start     # Runs dev server with proxy to API Gateway at http://localhost:8080
pnpm test      # Runs Vitest unit test suite
pnpm build     # Generates production CSR bundle in dist/web-app
```
