import { fireEvent, render, screen } from '@testing-library/angular';
import { TestBed } from '@angular/core/testing';
import { CatalogSearchComponent } from './catalog-search';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('CatalogSearchComponent', () => {
  it('should render catalog header and search input', async () => {
    const { fixture } = await render(CatalogSearchComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    });

    const httpMock = TestBed.inject(HttpTestingController);
    const req = httpMock.expectOne(r => r.url === '/api/v1/books');
    req.flush([]);

    fixture.detectChanges();

    expect(screen.getByText('Explorá el Catálogo de Libros')).toBeTruthy();
    expect(screen.getByRole('searchbox', { name: /buscar libros/i })).toBeTruthy();
  });

  it('should load the next page from the offset after a full page', async () => {
    const { fixture } = await render(CatalogSearchComponent, {
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    });
    const httpMock = TestBed.inject(HttpTestingController);
    const page = (from: number, size: number) =>
      Array.from({ length: size }, (_, i) => ({
        id: `b${from + i}`,
        title: `Libro ${from + i}`,
        authorName: 'Autora',
        coverUrl: null
      }));

    httpMock.expectOne(r => r.url === '/api/v1/books').flush(page(0, 12));
    fixture.detectChanges();
    fireEvent.click(screen.getByRole('button', { name: /cargar más/i }));

    const next = httpMock.expectOne(r => r.url === '/api/v1/books');
    expect(next.request.params.get('offset')).toBe('12');
    next.flush(page(12, 3));
    fixture.detectChanges();

    expect(screen.getByText('Libro 0')).toBeTruthy();
    expect(screen.getByText('Libro 14')).toBeTruthy();
    expect(screen.queryByRole('button', { name: /cargar más/i })).toBeNull();
  });

  it('should ask for two characters instead of sending a query the API rejects', async () => {
    const { fixture } = await render(CatalogSearchComponent, {
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    });
    const httpMock = TestBed.inject(HttpTestingController);
    httpMock.expectOne(r => r.url === '/api/v1/books').flush([]);

    fixture.componentInstance.searchForm.setValue({ query: 'a' });
    fixture.componentInstance.onSearch();
    fixture.detectChanges();

    httpMock.expectNone(r => r.url === '/api/v1/books');
    expect(screen.getByText('Seguí escribiendo')).toBeTruthy();
  });

  it('should retry the page that failed and request it only once', async () => {
    const { fixture } = await render(CatalogSearchComponent, {
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    });
    const httpMock = TestBed.inject(HttpTestingController);
    const book = (n: number) => ({ id: `b${n}`, title: `Libro ${n}`, authorName: 'Autora', coverUrl: null });
    const isSearch = (r: { url: string }) => r.url === '/api/v1/books';

    httpMock.expectOne(isSearch).flush(Array.from({ length: 12 }, (_, n) => book(n)));
    fixture.componentInstance.loadMore();
    fixture.componentInstance.loadMore();

    const pending = httpMock.match(isSearch).filter(r => !r.cancelled);
    expect(pending.length).toBe(1);
    pending[0].flush(null, { status: 503, statusText: 'Service Unavailable' });
    fixture.detectChanges();
    fireEvent.click(screen.getByRole('button', { name: /reintentar/i }));

    const retry = httpMock.expectOne(isSearch);
    expect(retry.request.params.get('offset')).toBe('12');
    retry.flush([book(12)]);
    fixture.detectChanges();

    expect(screen.getByText('Libro 0')).toBeTruthy();
    expect(screen.getByText('Libro 12')).toBeTruthy();
  });
});
