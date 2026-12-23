import { Injectable, inject } from '@angular/core';
import { BookFileResponse } from '../api/contracts/book-files';
import { LibraryEntryResponse } from '../api/contracts/library';
import { SessionStore } from '../auth/session.store';

const DATABASE = 'bookhub-offline';
const BOOKS = 'books';
const CONTENTS = 'contents';
const POSITIONS = 'positions';
type StoreName = typeof BOOKS | typeof CONTENTS | typeof POSITIONS;

export interface OfflineBook {
  entryId: string;
  userId: string;
  entry: LibraryEntryResponse;
  file: BookFileResponse;
}

export interface OfflinePosition {
  entryId: string;
  userId: string;
  /** Upload time of the file it belongs to: positions mean nothing in another file. */
  fileVersion: string;
  location: string;
  fraction: number;
  readAt: string;
  isSynced: boolean;
}

/**
 * Books and reading positions kept on this device for the current user.
 * It is a convenience on top of the server: when the browser refuses storage it acts as empty.
 */
@Injectable({ providedIn: 'root' })
export class OfflineLibrary {
  private readonly sessionStore = inject(SessionStore);
  private database: Promise<IDBDatabase> | null = null;

  async save(entry: LibraryEntryResponse, file: BookFileResponse, content: Blob | null): Promise<boolean> {
    const userId = this.userId();
    if (!userId) return false;
    return this.attempt(false, async () => {
      await this.run([BOOKS, CONTENTS], 'readwrite', transaction => {
        const book: OfflineBook = { entryId: entry.entryId, userId, entry, file };
        transaction.objectStore(BOOKS).put(book);
        if (content) transaction.objectStore(CONTENTS).put(content, entry.entryId);
      });
      // Asks the browser not to evict the books when the device runs low on space.
      void navigator.storage?.persist?.().catch(() => undefined);
      return true;
    });
  }

  async list(): Promise<OfflineBook[]> {
    const books = await this.owned<OfflineBook>(BOOKS);
    const positions = new Map((await this.positions()).map(position => [position.entryId, position]));
    return books.map(book => this.withPosition(book, positions.get(book.entryId)));
  }

  async get(entryId: string): Promise<{ book: OfflineBook; content: Blob } | null> {
    const book = (await this.owned<OfflineBook>(BOOKS)).find(candidate => candidate.entryId === entryId);
    if (!book) return null;
    const content = await this.attempt(null, () =>
      this.run<Blob | undefined>([CONTENTS], 'readonly', transaction =>
        transaction.objectStore(CONTENTS).get(entryId)
      )
    );
    return content ? { book, content } : null;
  }

  async remove(entryIds: string[]): Promise<void> {
    if (entryIds.length === 0) return;
    await this.attempt(undefined, () =>
      this.run([BOOKS, CONTENTS, POSITIONS], 'readwrite', transaction => {
        for (const name of [BOOKS, CONTENTS, POSITIONS]) {
          entryIds.forEach(entryId => transaction.objectStore(name).delete(entryId));
        }
      })
    );
  }

  /** Drops the books whose file was replaced or removed elsewhere. */
  async keepOnly(files: BookFileResponse[]): Promise<void> {
    const current = new Map(files.map(file => [file.entryId, file.uploadedAt]));
    const outdated = (await this.owned<OfflineBook>(BOOKS)).filter(
      book => current.get(book.entryId) !== book.file.uploadedAt
    );
    await this.remove(outdated.map(book => book.entryId));
  }

  async savePosition(position: Omit<OfflinePosition, 'userId'>): Promise<void> {
    const userId = this.userId();
    if (!userId) return;
    await this.attempt(undefined, () =>
      this.run([POSITIONS], 'readwrite', transaction =>
        transaction.objectStore(POSITIONS).put({ ...position, userId })
      )
    );
  }

  /** Leaves the position pending when the user kept reading while this one was being sent. */
  async markSynced(entryId: string, readAt: string): Promise<void> {
    await this.attempt(undefined, () =>
      // Compares and writes in one transaction, so that a later position cannot slip in between.
      this.run([POSITIONS], 'readwrite', transaction => {
        const positions = transaction.objectStore(POSITIONS);
        const request: IDBRequest<OfflinePosition | undefined> = positions.get(entryId);
        request.onsuccess = () => {
          const position = request.result;
          if (position?.readAt === readAt) positions.put({ ...position, isSynced: true });
        };
      })
    );
  }

  async position(entryId: string): Promise<OfflinePosition | null> {
    return (await this.positions()).find(position => position.entryId === entryId) ?? null;
  }

  async pendingPositions(): Promise<OfflinePosition[]> {
    return (await this.positions()).filter(position => !position.isSynced);
  }

  async clear(): Promise<void> {
    await this.attempt(undefined, () =>
      this.run([BOOKS, CONTENTS, POSITIONS], 'readwrite', transaction => {
        [BOOKS, CONTENTS, POSITIONS].forEach(name => transaction.objectStore(name).clear());
      })
    );
  }

  /** A shared device must not keep the books of whoever used it before. */
  async clearOtherUsers(): Promise<void> {
    const userId = this.userId();
    if (!userId) return;
    const records = await Promise.all([this.all<OfflineBook>(BOOKS), this.all<OfflinePosition>(POSITIONS)]);
    const foreign = records.flat().filter(record => record.userId !== userId);
    await this.remove(foreign.map(record => record.entryId));
  }

  private withPosition(book: OfflineBook, position: OfflinePosition | undefined): OfflineBook {
    if (position?.fileVersion !== book.file.uploadedAt) return book;
    const { location, fraction, readAt } = position;
    return { ...book, file: { ...book.file, position: { location, fraction, updatedAt: readAt } } };
  }

  private userId(): string | null {
    return this.sessionStore.user()?.userId ?? null;
  }

  private positions(): Promise<OfflinePosition[]> {
    return this.owned<OfflinePosition>(POSITIONS);
  }

  private async owned<T extends { userId: string }>(name: StoreName): Promise<T[]> {
    const userId = this.userId();
    return userId ? (await this.all<T>(name)).filter(record => record.userId === userId) : [];
  }

  private all<T>(name: StoreName): Promise<T[]> {
    return this.attempt([], () =>
      this.run<T[]>([name], 'readonly', transaction => transaction.objectStore(name).getAll())
    );
  }

  private async attempt<T>(fallback: T, action: () => Promise<T>): Promise<T> {
    if (typeof indexedDB === 'undefined') return fallback;
    try {
      return await action();
    } catch (error) {
      console.warn('The offline library is not available', error);
      return fallback;
    }
  }

  private async run<T>(
    stores: StoreName[],
    mode: IDBTransactionMode,
    work: (transaction: IDBTransaction) => IDBRequest | void
  ): Promise<T> {
    const database = await this.open();
    return new Promise<T>((resolve, reject) => {
      const transaction = database.transaction(stores, mode);
      const request = work(transaction);
      transaction.oncomplete = () => resolve(request?.result as T);
      transaction.onerror = () => reject(transaction.error);
      transaction.onabort = () => reject(transaction.error);
    });
  }

  private open(): Promise<IDBDatabase> {
    this.database ??= new Promise<IDBDatabase>((resolve, reject) => {
      const request = indexedDB.open(DATABASE, 1);
      request.onupgradeneeded = () => {
        request.result.createObjectStore(BOOKS, { keyPath: 'entryId' });
        request.result.createObjectStore(CONTENTS);
        request.result.createObjectStore(POSITIONS, { keyPath: 'entryId' });
      };
      request.onsuccess = () => {
        // Phones close idle databases; the next use opens it again.
        request.result.onclose = () => (this.database = null);
        resolve(request.result);
      };
      request.onerror = () => {
        this.database = null;
        reject(request.error);
      };
    });
    return this.database;
  }
}
