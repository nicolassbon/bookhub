import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { LibraryService } from './library.service';

describe('LibraryService', () => {
  let service: LibraryService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        LibraryService,
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    });

    service = TestBed.inject(LibraryService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should fetch user library books', () => {
    service.getUserBooks('READING').subscribe(books => {
      expect(books.length).toBe(1);
    });

    const req = httpMock.expectOne('/api/v1/library/me/books?state=READING');
    expect(req.request.method).toBe('GET');

    req.flush([
      {
        entryId: 'e1',
        userId: 'u1',
        bookId: 'b1',
        book: { title: 'Dune', coverUrl: null, pageCount: 400 },
        state: 'READING',
        progress: { pagesRead: 150, percentage: 37 },
        startedAt: null,
        finishedAt: null,
        addedAt: '2026-07-23T20:00:00Z'
      }
    ]);
  });

  it('should add book to library with its initial state', () => {
    service.addBookToLibrary('b1', 'READING').subscribe();

    const req = httpMock.expectOne('/api/v1/library/books');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ bookId: 'b1', initialState: 'READING' });
    req.flush({
        entryId: 'e1',
        userId: 'u1',
        bookId: 'b1',
        book: { title: 'Dune', coverUrl: null, pageCount: 400 },
        state: 'READING',
        progress: { pagesRead: 0, percentage: 0 },
        startedAt: null,
        finishedAt: null,
        addedAt: '2026-07-23T20:00:00Z'
      });
  });

  it('should update reading progress by pages read', () => {
    let percentage: number | null = null;
    service.updateReadingProgress('e1', 200).subscribe(res => (percentage = res.completionPercentage));

    const req = httpMock.expectOne('/api/v1/library/books/e1/progress');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ pagesRead: 200 });
    req.flush({ entryId: 'e1', pagesRead: 200, completionPercentage: 50, readingState: 'READING' });
    expect(percentage).toBe(50);
  });
});
