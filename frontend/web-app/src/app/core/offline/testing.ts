import { IDBFactory } from 'fake-indexeddb';
import { BookFileResponse } from '../api/contracts/book-files';
import { SessionUser } from '../api/contracts/auth';
import { LibraryEntryResponse } from '../api/contracts/library';

export const READER: SessionUser = { userId: 'u1', username: 'ana', displayName: 'Ana', role: 'USER' };
export const OTHER_READER: SessionUser = { ...READER, userId: 'u2', username: 'beto' };

/** Gives the test an empty database; call the result to restore the environment. */
export function useFakeIndexedDb(): () => void {
  const scope = globalThis as { indexedDB?: unknown };
  const original = scope.indexedDB;
  scope.indexedDB = new IDBFactory();
  return () => (scope.indexedDB = original);
}

export function entryOf(entryId: string, title = 'Rayuela'): LibraryEntryResponse {
  return {
    entryId,
    userId: READER.userId,
    bookId: `book-${entryId}`,
    book: { title, coverUrl: null, pageCount: 600 },
    state: 'READING',
    progress: { pagesRead: 0, percentage: 0 },
    startedAt: null,
    finishedAt: null,
    addedAt: '2026-01-01T00:00:00Z'
  };
}

export function fileOf(entryId: string, overrides: Partial<BookFileResponse> = {}): BookFileResponse {
  return {
    entryId,
    format: 'EPUB',
    fileName: 'rayuela.epub',
    sizeBytes: 4,
    uploadedAt: '2026-12-01T00:00:00Z',
    position: null,
    ...overrides
  };
}
