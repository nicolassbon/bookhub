import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { BookDetail, BookSummary } from '../api/contracts/catalog';

export const CATALOG_PAGE_SIZE = 12;

/** Shortest query the API accepts. */
export const MIN_QUERY_LENGTH = 2;

/**
 * The API has no "list all" endpoint and requires a query, so browsing without
 * one searches for a word that matches many titles.
 */
export const BROWSE_QUERY = 'the';

@Injectable({
  providedIn: 'root'
})
export class CatalogService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/books';

  searchBooks(query = '', limit = CATALOG_PAGE_SIZE, offset = 0): Observable<BookSummary[]> {
    const params = new HttpParams()
      .set('q', query.trim() || BROWSE_QUERY)
      .set('limit', limit)
      .set('offset', offset);

    return this.http.get<BookSummary[]>(this.baseUrl, { params });
  }

  getBookById(id: string): Observable<BookDetail> {
    return this.http.get<BookDetail>(`${this.baseUrl}/${id}`);
  }
}
