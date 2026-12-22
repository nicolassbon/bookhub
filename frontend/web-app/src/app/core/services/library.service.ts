import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  AddBookToLibraryRequest,
  LibraryEntryResponse,
  ReadingState,
  UpdateProgressRequest,
  UpdateProgressResponse
} from '../api/contracts/library';

@Injectable({
  providedIn: 'root'
})
export class LibraryService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/library';

  getUserBooks(state?: ReadingState): Observable<LibraryEntryResponse[]> {
    let params = new HttpParams();
    if (state) {
      params = params.set('state', state);
    }
    return this.http.get<LibraryEntryResponse[]>(`${this.baseUrl}/me/books`, { params });
  }

  addBookToLibrary(bookId: string, initialState: ReadingState): Observable<LibraryEntryResponse> {
    const body: AddBookToLibraryRequest = { bookId, initialState };
    return this.http.post<LibraryEntryResponse>(`${this.baseUrl}/books`, body);
  }

  getEntry(entryId: string): Observable<LibraryEntryResponse> {
    return this.http.get<LibraryEntryResponse>(`${this.baseUrl}/books/${entryId}`);
  }

  updateReadingState(entryId: string, state: ReadingState): Observable<LibraryEntryResponse> {
    return this.http.patch<LibraryEntryResponse>(`${this.baseUrl}/books/${entryId}/state`, { state });
  }

  updateReadingProgress(entryId: string, pagesRead: number): Observable<UpdateProgressResponse> {
    const body: UpdateProgressRequest = { pagesRead };
    return this.http.patch<UpdateProgressResponse>(`${this.baseUrl}/books/${entryId}/progress`, body);
  }

  removeBookFromLibrary(entryId: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/books/${entryId}`);
  }
}
