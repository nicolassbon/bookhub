import { TestBed } from '@angular/core/testing';
import { SessionStore } from '../auth/session.store';
import { OfflineLibrary } from './offline-library';
import { OTHER_READER, READER, entryOf, fileOf, useFakeIndexedDb } from './testing';

describe('OfflineLibrary', () => {
  let restore: () => void;
  let library: OfflineLibrary;
  let session: SessionStore;

  beforeEach(() => {
    restore = useFakeIndexedDb();
    library = TestBed.inject(OfflineLibrary);
    session = TestBed.inject(SessionStore);
    session.setSession('token', READER);
  });
  afterEach(() => restore());

  const position = (readAt: string, overrides = {}) => ({
    entryId: 'e1',
    fileVersion: fileOf('e1').uploadedAt,
    location: 'here',
    fraction: 0.4,
    readAt,
    isSynced: false,
    ...overrides
  });

  it('keeps books with their content and removes them', async () => {
    expect(await library.save(entryOf('e1'), fileOf('e1'), new Blob(['book']))).toBe(true);

    expect((await library.list()).map(book => book.entry.book.title)).toEqual(['Rayuela']);
    expect((await library.get('e1'))?.content).toBeTruthy();

    await library.remove(['e1']);
    expect(await library.list()).toEqual([]);
    expect(await library.get('e1')).toBeNull();
  });

  it('refreshes the details without losing the content', async () => {
    await library.save(entryOf('e1'), fileOf('e1'), new Blob(['book']));
    await library.save(entryOf('e1', 'Rayuela (1963)'), fileOf('e1'), null);

    const stored = await library.get('e1');
    expect(stored?.book.entry.book.title).toBe('Rayuela (1963)');
    expect(stored?.content).toBeTruthy();
  });

  it('hides the books of other users and deletes them when asked', async () => {
    await library.save(entryOf('e1'), fileOf('e1'), new Blob(['book']));
    await library.savePosition(position('2026-12-02T00:00:00Z'));
    session.setSession('token', OTHER_READER);

    expect(await library.list()).toEqual([]);
    expect(await library.get('e1')).toBeNull();
    expect(await library.pendingPositions()).toEqual([]);

    await library.clearOtherUsers();
    session.setSession('token', READER);
    expect(await library.list()).toEqual([]);
    expect(await library.position('e1')).toBeNull();
  });

  it('drops books whose file was replaced or removed on the server', async () => {
    for (const id of ['same', 'replaced', 'removed']) {
      await library.save(entryOf(id), fileOf(id), new Blob(['book']));
    }

    await library.keepOnly([fileOf('same'), fileOf('replaced', { uploadedAt: '2026-12-09T00:00:00Z' })]);

    expect((await library.list()).map(book => book.entryId)).toEqual(['same']);
  });

  it('lists books with the last position of this device, unless it belongs to another file', async () => {
    await library.save(entryOf('e1'), fileOf('e1'), new Blob(['book']));
    await library.savePosition(position('2026-12-02T00:00:00Z'));
    expect((await library.list())[0].file.position?.fraction).toBe(0.4);

    await library.savePosition(position('2026-12-02T00:00:00Z', { fileVersion: 'older' }));
    expect((await library.list())[0].file.position).toBeNull();
  });

  it('keeps a position pending when a later one replaced it', async () => {
    await library.savePosition(position('2026-12-02T00:00:00Z'));
    await library.markSynced('e1', '2026-12-01T00:00:00Z');
    expect(await library.pendingPositions()).toHaveLength(1);

    await library.markSynced('e1', '2026-12-02T00:00:00Z');
    expect(await library.pendingPositions()).toEqual([]);
    expect((await library.position('e1'))?.location).toBe('here');
  });

  it('does not lose a position saved while the previous one is marked as sent', async () => {
    await library.savePosition(position('2026-12-02T00:00:00Z'));

    await Promise.all([
      library.markSynced('e1', '2026-12-02T00:00:00Z'),
      library.savePosition(position('2026-12-03T00:00:00Z', { location: 'later' }))
    ]);

    expect((await library.pendingPositions()).map(pending => pending.location)).toEqual(['later']);
  });

  it('acts as empty when the browser has no storage', async () => {
    restore();
    delete (globalThis as { indexedDB?: unknown }).indexedDB;

    expect(await library.save(entryOf('e1'), fileOf('e1'), new Blob(['book']))).toBe(false);
    expect(await library.list()).toEqual([]);
  });
});
