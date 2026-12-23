import { render, screen } from '@testing-library/angular';
import { TestBed } from '@angular/core/testing';
import { SessionStore } from '../../core/auth/session.store';
import { OfflineLibrary } from '../../core/offline/offline-library';
import { READER, entryOf, fileOf, useFakeIndexedDb } from '../../core/offline/testing';
import { LibraryListComponent } from './library-list';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('LibraryListComponent', () => {
  it('should render filter tabs and user books', async () => {
    const { fixture } = await render(LibraryListComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    });

    const httpMock = TestBed.inject(HttpTestingController);
    const req = httpMock.expectOne('/api/v1/library/me/books');
    req.flush([
      {
        entryId: 'e1',
        userId: 'u1',
        bookId: 'b1',
        book: { title: 'Rayuela', coverUrl: null, pageCount: 600 },
        state: 'READING',
        progress: { pagesRead: 150, percentage: 25 },
        startedAt: null,
        finishedAt: null,
        addedAt: '2026-07-23T20:00:00Z'
      }
    ]);

    fixture.detectChanges();

    expect(screen.getByRole('tab', { name: 'Todos' })).toBeTruthy();
    expect(screen.getByText('Rayuela').getAttribute('href')).toBe('/catalog/books/b1');
    expect(screen.getByText('25%')).toBeTruthy();
    expect(screen.getByText('Página 150 de 600')).toBeTruthy();

    fixture.componentInstance.updateProgress('e1', '300');
    httpMock
      .expectOne('/api/v1/library/books/e1/progress')
      .flush({ entryId: 'e1', pagesRead: 300, completionPercentage: 50, readingState: 'READING' });
    fixture.detectChanges();

    expect(screen.getByText('Rayuela')).toBeTruthy();
    expect(screen.getByText('50%')).toBeTruthy();
    expect(screen.getByText('Página 300 de 600')).toBeTruthy();
  });

  describe('without a connection', () => {
    let restore: () => void;
    beforeEach(() => (restore = useFakeIndexedDb()));
    afterEach(() => restore());

    async function showDeviceView() {
      TestBed.configureTestingModule({
        providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
      });
      TestBed.inject(SessionStore).user.set(READER);
      await TestBed.inject(OfflineLibrary).save(entryOf('e1'), fileOf('e1'), new Blob(['book']));

      const fixture = TestBed.createComponent(LibraryListComponent);
      fixture.detectChanges();
      const httpMock = TestBed.inject(HttpTestingController);
      httpMock.expectOne('/api/v1/library/me/files').error(new ProgressEvent('error'));
      httpMock.expectOne('/api/v1/library/me/books').error(new ProgressEvent('error'));
      await vi.waitFor(() => expect(fixture.componentInstance.isLoading()).toBe(false));
      fixture.detectChanges();
      return { fixture, httpMock };
    }

    it('shows only the books of this device and what works with them', async () => {
      const { fixture, httpMock } = await showDeviceView();

      expect(screen.getByRole('link', { name: 'Leer' }).getAttribute('href')).toBe('/library/e1/read');
      expect(screen.getByText(/En este dispositivo/)).toBeTruthy();
      expect(screen.queryByRole('button', { name: 'Actualizar' })).toBeNull();
      expect(screen.queryByText('Reemplazar archivo')).toBeNull();

      screen.getByRole('button', { name: 'Reintentar' }).click();
      httpMock.expectOne('/api/v1/library/me/books').flush([entryOf('e1'), entryOf('e2', 'Ficciones')]);
      httpMock.expectOne('/api/v1/library/me/files').flush([fileOf('e1')]);
      fixture.detectChanges();

      expect(screen.getByText('Ficciones')).toBeTruthy();
      expect(screen.queryByRole('button', { name: 'Reintentar' })).toBeNull();
    });

    it('lists the files again when a filter change brings the server back', async () => {
      const { fixture, httpMock } = await showDeviceView();

      screen.getByRole('tab', { name: /Leyendo/ }).click();
      httpMock.expectOne('/api/v1/library/me/books?state=READING').flush([entryOf('e1')]);
      httpMock.expectOne('/api/v1/library/me/files').flush([fileOf('e1')]);
      fixture.detectChanges();

      httpMock.verify();
      expect(screen.queryByRole('button', { name: 'Reintentar' })).toBeNull();
      expect(screen.getByRole('button', { name: 'Actualizar' })).toBeTruthy();
    });

    it('asks for the files once when they fail before the books arrive', async () => {
      const { fixture, httpMock } = await showDeviceView();

      screen.getByRole('button', { name: 'Reintentar' }).click();
      const books = httpMock.expectOne('/api/v1/library/me/books');
      httpMock.expectOne('/api/v1/library/me/files').error(new ProgressEvent('error'));
      books.flush([entryOf('e1')]);
      fixture.detectChanges();

      httpMock.verify();
      expect(screen.queryByRole('button', { name: 'Reintentar' })).toBeNull();
    });
  });
});
