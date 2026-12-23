import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { fireEvent, render, screen } from '@testing-library/angular';
import { SessionStore } from '../../core/auth/session.store';
import { OfflineLibrary } from '../../core/offline/offline-library';
import { READER, entryOf, fileOf, useFakeIndexedDb } from '../../core/offline/testing';
import { ReaderComponent } from './reader';
import { ReaderEngine, ReaderEngineFactory, ReaderOpenOptions, tapZone } from './reader-engine';

const ENTRY = '/api/v1/library/books/e1';

class FakeEngine implements ReaderEngine {
  options!: ReaderOpenOptions;
  failure: Error | null = null;
  openChapter = vi.fn().mockResolvedValue(undefined);
  toc = [{ label: 'Capítulo 1', depth: 0, open: this.openChapter }];
  turnLeft = vi.fn();
  turnRight = vi.fn();
  goToFraction = vi.fn();
  setAppearance = vi.fn();
  close = vi.fn();

  async open(options: ReaderOpenOptions) {
    this.options = options;
    if (this.failure) throw this.failure;
    options.onRelocate({ location: 'start', fraction: 0.1, label: 'Capítulo 1' });
  }
}

describe('ReaderComponent', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
  });
  afterEach(() => vi.useRealTimers());

  async function setup(
    options: { percentage?: number; location?: string; failure?: Error; state?: string } = {}
  ) {
    const engine = new FakeEngine();
    engine.failure = options.failure ?? null;
    const view = await render(ReaderComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ReaderEngineFactory, useValue: { create: async () => engine } },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: { get: () => 'e1' } } }
        }
      ]
    });
    const httpMock = TestBed.inject(HttpTestingController);
    const settle = async () => {
      // Opening a book also consults the storage of the device, one step at a time.
      for (let step = 0; step < 20; step++) await vi.advanceTimersByTimeAsync(0);
      view.fixture.detectChanges();
    };
    httpMock.expectOne(ENTRY).flush({
      entryId: 'e1',
      book: { title: 'Rayuela', coverUrl: null, pageCount: 600 },
      state: options.state ?? 'READING',
      progress: { pagesRead: 0, percentage: options.percentage ?? 0 }
    });
    httpMock.expectOne(`${ENTRY}/file`).flush({
      entryId: 'e1',
      format: 'EPUB',
      position: options.location ? { location: options.location, fraction: 0.5 } : null
    });
    await settle();
    httpMock.expectOne(`${ENTRY}/file/content`).flush(new Blob(['book']));
    await settle();
    await settle();
    return { ...view, engine, httpMock, settle };
  }

  it('resumes from the saved location', async () => {
    const { engine } = await setup({ location: 'cfi-1', percentage: 20 });

    expect(engine.options.start).toEqual({ location: 'cfi-1' });
    expect(screen.queryByRole('heading', { name: 'Rayuela' })).toBeNull();
  });

  it('starts from the progress registered by hand when nothing was read here yet', async () => {
    const { engine } = await setup({ percentage: 25 });

    expect(engine.options.start).toEqual({ fraction: 0.25 });
    expect(screen.getByRole('heading', { name: 'Rayuela' })).toBeTruthy();
    expect(screen.getByText('10%')).toBeTruthy();
  });

  it('starts finished books from the beginning', async () => {
    const { engine } = await setup({ percentage: 100, state: 'READ' });

    expect(engine.options.start).toBeNull();
  });

  it('saves the last position once the reader stops turning pages', async () => {
    const { engine, httpMock } = await setup();
    await vi.advanceTimersByTimeAsync(5000);
    httpMock.expectNone(`${ENTRY}/file/position`);

    engine.options.onRelocate({ location: 'p2', fraction: 0.2, label: '' });
    engine.options.onRelocate({ location: 'p3', fraction: 0.3, label: '' });
    await vi.advanceTimersByTimeAsync(1500);

    const request = httpMock.expectOne({ method: 'PUT', url: `${ENTRY}/file/position` });
    expect(request.request.body).toEqual({ location: 'p3', fraction: 0.3 });
  });

  it('saves a pending position on leaving and closes the book', async () => {
    const { engine, httpMock, fixture } = await setup();
    engine.options.onRelocate({ location: 'p2', fraction: 0.2, label: '' });

    fixture.destroy();

    httpMock.expectOne(`${ENTRY}/file/position`);
    expect(engine.close).toHaveBeenCalled();
  });

  it('tries again after a position could not be saved', async () => {
    const { engine, httpMock, fixture } = await setup();
    vi.spyOn(console, 'error').mockImplementationOnce(() => undefined);
    engine.options.onRelocate({ location: 'p2', fraction: 0.2, label: '' });
    await vi.advanceTimersByTimeAsync(1500);
    httpMock.expectOne(`${ENTRY}/file/position`).error(new ProgressEvent('offline'));

    fixture.destroy();

    httpMock.expectOne(`${ENTRY}/file/position`);
  });

  it('turns pages with the sides and the arrow keys and hides the controls', async () => {
    const { engine, settle } = await setup();

    engine.options.onTap('right');
    fireEvent.keyDown(window, { key: 'ArrowLeft' });
    await settle();
    expect(engine.turnRight).toHaveBeenCalledOnce();
    expect(engine.turnLeft).toHaveBeenCalledOnce();
    expect(screen.queryByRole('heading', { name: 'Rayuela' })).toBeNull();

    engine.options.onTap('center');
    await settle();
    expect(screen.getByRole('heading', { name: 'Rayuela' })).toBeTruthy();
  });

  it('opens a chapter from the table of contents', async () => {
    const { engine, settle } = await setup();

    fireEvent.click(screen.getByRole('button', { name: 'Índice' }));
    await settle();
    fireEvent.click(screen.getByRole('button', { name: 'Capítulo 1' }));
    await settle();

    expect(engine.openChapter).toHaveBeenCalledOnce();
    expect(screen.queryByRole('navigation', { name: 'Índice' })).toBeNull();
  });

  it('applies and remembers the appearance', async () => {
    const { engine, settle } = await setup();

    fireEvent.click(screen.getByRole('button', { name: 'Apariencia' }));
    await settle();
    fireEvent.click(screen.getByRole('button', { name: 'Oscuro' }));
    fireEvent.click(screen.getByRole('button', { name: 'Más grande' }));

    expect(engine.setAppearance).toHaveBeenLastCalledWith({ theme: 'dark', scale: 1.1 });
    expect(JSON.parse(localStorage.getItem('bookhub.reader')!)).toEqual({
      theme: 'dark',
      scale: { EPUB: 1.1 }
    });
  });

  it('offers to finish the book only at the end', async () => {
    const { engine, httpMock, settle } = await setup();
    expect(screen.queryByRole('button', { name: 'Marcar como leído' })).toBeNull();

    engine.options.onRelocate({ location: 'end', fraction: 1, label: '' });
    await settle();
    fireEvent.click(screen.getByRole('button', { name: 'Marcar como leído' }));
    const request = httpMock.expectOne({ method: 'PATCH', url: `${ENTRY}/state` });
    expect(request.request.body).toEqual({ state: 'READ' });
    request.flush({ entryId: 'e1', book: { title: 'Rayuela' }, state: 'READ' });
    await settle();

    expect(screen.queryByRole('button', { name: 'Marcar como leído' })).toBeNull();
  });

  it('explains when the file cannot be opened', async () => {
    vi.spyOn(console, 'error').mockImplementationOnce(() => undefined);
    const { engine } = await setup({ failure: new Error('broken') });

    expect(screen.getByRole('alert').textContent).toContain('No se pudo abrir el archivo');
    expect(engine.close).toHaveBeenCalled();
  });

  describe('without a connection', () => {
    let restore: () => void;
    beforeEach(() => {
      vi.useRealTimers();
      restore = useFakeIndexedDb();
    });
    afterEach(() => restore());

    async function openOffline(prepare: (library: OfflineLibrary) => Promise<unknown>) {
      const engine = new FakeEngine();
      TestBed.configureTestingModule({
        providers: [
          provideHttpClient(),
          provideHttpClientTesting(),
          provideRouter([]),
          { provide: ReaderEngineFactory, useValue: { create: async () => engine } },
          { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => 'e1' } } } }
        ]
      });
      TestBed.inject(SessionStore).user.set(READER);
      const library = TestBed.inject(OfflineLibrary);
      await prepare(library);
      const fixture = TestBed.createComponent(ReaderComponent);
      fixture.detectChanges();
      const httpMock = TestBed.inject(HttpTestingController);
      httpMock.expectOne(`${ENTRY}/file`);
      httpMock.expectOne(ENTRY).error(new ProgressEvent('error'));
      await vi.waitFor(() => expect(fixture.componentInstance.isLoading()).toBe(false));
      return { engine, fixture, httpMock, library };
    }

    it('opens the copy of this device where it was left and keeps the new position', async () => {
      const file = fileOf('e1');
      const { engine, fixture, httpMock, library } = await openOffline(async library => {
        await library.save(entryOf('e1'), file, new Blob(['book']));
        await library.savePosition({
          entryId: 'e1',
          fileVersion: file.uploadedAt,
          location: 'offline-place',
          fraction: 0.6,
          readAt: '2026-12-10T10:00:00Z',
          isSynced: false
        });
      });
      expect(engine.options.start).toEqual({ location: 'offline-place' });

      vi.spyOn(console, 'error').mockImplementationOnce(() => undefined);
      engine.options.onRelocate({ location: 'next-place', fraction: 0.7, label: '' });
      fixture.destroy();
      httpMock.expectOne(`${ENTRY}/file/position`).error(new ProgressEvent('error'));

      await vi.waitFor(async () =>
        expect((await library.pendingPositions()).map(position => position.location)).toEqual(['next-place'])
      );
    });

    it('explains that the book is not on this device', async () => {
      const { fixture } = await openOffline(async () => undefined);

      expect(fixture.componentInstance.errorMessage()).toContain('no está guardado en este dispositivo');
    });
  });

  it('splits the screen into tap zones', () => {
    expect([10, 200, 380].map(x => tapZone(x, 390))).toEqual(['left', 'center', 'right']);
  });
});
