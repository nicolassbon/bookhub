import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpEvent } from '@angular/common/http';
import { Observable } from 'rxjs';
import { BookFileResponse, SaveReadingPositionRequest } from '../api/contracts/book-files';

/** The service worker would hide the progress of large transfers. */
const BYPASS_SERVICE_WORKER = { 'ngsw-bypass': 'true' };

@Injectable({
  providedIn: 'root'
})
export class BookFilesService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/library';

  getFiles(): Observable<BookFileResponse[]> {
    return this.http.get<BookFileResponse[]>(`${this.baseUrl}/me/files`);
  }

  getFile(entryId: string): Observable<BookFileResponse> {
    return this.http.get<BookFileResponse>(this.fileUrl(entryId));
  }

  upload(entryId: string, file: File): Observable<HttpEvent<BookFileResponse>> {
    const body = new FormData();
    body.append('file', file, file.name);
    return this.http.put<BookFileResponse>(this.fileUrl(entryId), body, {
      headers: BYPASS_SERVICE_WORKER,
      observe: 'events',
      reportProgress: true
    });
  }

  download(entryId: string): Observable<HttpEvent<Blob>> {
    return this.http.get(`${this.fileUrl(entryId)}/content`, {
      headers: BYPASS_SERVICE_WORKER,
      observe: 'events',
      reportProgress: true,
      responseType: 'blob'
    });
  }

  remove(entryId: string): Observable<void> {
    return this.http.delete<void>(this.fileUrl(entryId));
  }

  savePosition(entryId: string, position: SaveReadingPositionRequest): Observable<void> {
    return this.http.put<void>(`${this.fileUrl(entryId)}/position`, position);
  }

  private fileUrl(entryId: string): string {
    return `${this.baseUrl}/books/${entryId}/file`;
  }
}
