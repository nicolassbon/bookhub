import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { authInterceptor } from '../auth/auth.interceptor';
import { SessionStore } from '../auth/session.store';
import { OfflineLibrary } from './offline-library';
import { OfflineSync } from './offline-sync';
import { READER, fileOf, useFakeIndexedDb } from './testing';

const FILE = '/api/v1/library/books/e1/file';

describe('OfflineSync', () => {
  let restore: () => void;
  let http: HttpTestingController;
  let library: OfflineLibrary;
  let session: SessionStore;

  beforeEach(async () => {
    restore = useFakeIndexedDb();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    });
    http = TestBed.inject(HttpTestingController);
    library = TestBed.inject(OfflineLibrary);
    session = TestBed.inject(SessionStore);
    session.setSession('token', READER);
    await library.savePosition({
      entryId: 'e1',
      fileVersion: fileOf('e1').uploadedAt,
      location: 'offline-place',
      fraction: 0.6,
      readAt: '2026-12-10T10:00:00Z',
      isSynced: false
    });
  });
  afterEach(() => {
    vi.restoreAllMocks();
    restore();
  });

  const request = (method: string, url: string) => vi.waitFor(() => http.expectOne({ method, url }));

  it('sends what was read without a connection', async () => {
    const sync = TestBed.inject(OfflineSync);
    const done = sync.sync();

    (await request('GET', FILE)).flush(
      fileOf('e1', { position: { location: 'old', fraction: 0.1, updatedAt: '2026-12-09T10:00:00Z' } })
    );
    const sent = await request('PUT', `${FILE}/position`);
    expect(sent.request.body).toEqual({ location: 'offline-place', fraction: 0.6 });
    sent.flush(null);
    await done;

    expect(await library.pendingPositions()).toEqual([]);
    expect(sync.revision()).toBe(1);
  });

  it('does not overwrite a later reading from another device', async () => {
    const sync = TestBed.inject(OfflineSync);
    const done = sync.sync();

    (await request('GET', FILE)).flush(
      fileOf('e1', { position: { location: 'phone', fraction: 0.8, updatedAt: '2026-12-11T10:00:00Z' } })
    );
    await done;

    http.expectNone(`${FILE}/position`);
    expect(await library.pendingPositions()).toEqual([]);
    expect(sync.revision()).toBe(0);
  });

  it('keeps the position while the server is out of reach', async () => {
    const done = TestBed.inject(OfflineSync).sync();
    (await request('GET', FILE)).error(new ProgressEvent('error'));
    await done;

    expect(await library.pendingPositions()).toHaveLength(1);
  });

  it('forgets books that no longer have a file', async () => {
    const done = TestBed.inject(OfflineSync).sync();
    (await request('GET', FILE)).flush({}, { status: 404, statusText: 'Not Found' });
    await done;

    expect(await library.pendingPositions()).toEqual([]);
  });

  it('recovers the session when the connection returns', async () => {
    session.accessToken.set(null);
    const sync = TestBed.inject(OfflineSync);
    expect(session.isOffline()).toBe(true);

    const done = sync.reconnect();
    (await request('POST', '/api/v1/auth/refresh')).flush({ accessToken: 'fresh', expiresIn: 900, user: READER });
    (await request('GET', FILE)).flush(fileOf('e1', { uploadedAt: 'another file' }));
    await done;

    expect(session.isAuthenticated()).toBe(true);
    expect(session.isOffline()).toBe(false);
    // Nothing was sent, but open screens still have to leave the offline view.
    expect(sync.revision()).toBe(1);
  });

  it('keeps the recovered session when sending what was read fails', async () => {
    session.accessToken.set(null);
    vi.spyOn(library, 'clearOtherUsers').mockRejectedValue(new Error('IndexedDB is unavailable'));
    const logged = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const sync = TestBed.inject(OfflineSync);

    const done = sync.reconnect();
    (await request('POST', '/api/v1/auth/refresh')).flush({ accessToken: 'fresh', expiresIn: 900, user: READER });
    await done;

    expect(session.user()).toEqual(READER);
    expect(session.isAuthenticated()).toBe(true);
    expect(session.isOffline()).toBe(false);
    expect(sync.revision()).toBe(1);
    expect(await library.pendingPositions()).toHaveLength(1);
    expect(logged).toHaveBeenCalled();
  });

  it('renews the session once when the phone wakes up and reconnects at the same time', async () => {
    session.accessToken.set(null);
    const sync = TestBed.inject(OfflineSync);

    void sync.reconnect();
    void sync.reconnect();

    // expectOne fails when there are two.
    await request('POST', '/api/v1/auth/refresh');
  });

  it('ends the session when the server rejects it', async () => {
    session.accessToken.set(null);
    const done = TestBed.inject(OfflineSync).reconnect();
    (await request('POST', '/api/v1/auth/refresh')).flush({}, { status: 401, statusText: 'Unauthorized' });
    await done;

    expect(session.user()).toBeNull();
  });
});
