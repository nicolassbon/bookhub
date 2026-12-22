import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { BROWSE_QUERY, CatalogService } from './catalog.service';

describe('CatalogService', () => {
  let service: CatalogService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        CatalogService,
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    });

    service = TestBed.inject(CatalogService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should search with the limit and offset the API expects', () => {
    let titles: string[] = [];
    service.searchBooks('  Dune ', 10, 20).subscribe(books => (titles = books.map(b => b.title)));

    const req = httpMock.expectOne(request => request.url === '/api/v1/books');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('q')).toBe('Dune');
    expect(req.request.params.get('limit')).toBe('10');
    expect(req.request.params.get('offset')).toBe('20');

    req.flush([{ id: 'b1', title: 'Dune', authorName: 'Frank Herbert', coverUrl: null }]);
    expect(titles).toEqual(['Dune']);
  });

  it('should fall back to the browse query because the API requires q', () => {
    service.searchBooks('   ').subscribe();

    const req = httpMock.expectOne(request => request.url === '/api/v1/books');
    expect(req.request.params.get('q')).toBe(BROWSE_QUERY);
    req.flush([]);
  });

  it('should fetch book detail by id', () => {
    let author: string | null = null;
    service.getBookById('b1').subscribe(book => (author = book.authorName));

    const req = httpMock.expectOne('/api/v1/books/b1');
    expect(req.request.method).toBe('GET');

    req.flush({ id: 'b1', title: 'Dune', authorName: 'Frank Herbert', isbn13: '9781402523601', sourceReference: 'OL893414W', coverUrl: null, publishedYear: 1965 });
    expect(author).toBe('Frank Herbert');
  });
});
