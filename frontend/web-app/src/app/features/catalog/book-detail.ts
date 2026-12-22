import { Component, inject, signal, OnInit } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { CatalogService } from '../../core/services/catalog.service';
import { LibraryService } from '../../core/services/library.service';
import { SessionStore } from '../../core/auth/session.store';
import { BookDetail } from '../../core/api/contracts/catalog';
import { LibraryEntryResponse, ReadingState } from '../../core/api/contracts/library';
import { BookFileResponse } from '../../core/api/contracts/book-files';
import { BookFilesService } from '../../core/services/book-files.service';
import { BookFileActionsComponent } from '../library/book-file-actions';
import { LoadingStateComponent } from '../shared/components/loading';
import { ErrorStateComponent } from '../shared/components/error';
import { normalizeHttpError } from '../../core/api/error-normalizer';
import { BookReviewsComponent } from '../reviews/book-reviews';

@Component({
  selector: 'app-book-detail',
  standalone: true,
  imports: [RouterLink, LoadingStateComponent, ErrorStateComponent, BookReviewsComponent, BookFileActionsComponent],
  templateUrl: './book-detail.html',
  styleUrl: './book-detail.scss'
})
export class BookDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly catalogService = inject(CatalogService);
  private readonly libraryService = inject(LibraryService);
  private readonly sessionStore = inject(SessionStore);

  private readonly bookFilesService = inject(BookFilesService);

  readonly libraryEntry = signal<LibraryEntryResponse | null>(null);
  readonly bookFile = signal<BookFileResponse | null>(null);
  readonly book = signal<BookDetail | null>(null);
  readonly isLoading = signal(true);
  readonly isAdding = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly isSuccessMessage = signal<string | null>(null);

  ngOnInit() {
    this.loadBookDetail();
  }

  loadBookDetail() {
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      this.errorMessage.set('Identificador de libro no válido.');
      this.isLoading.set(false);
      return;
    }

    this.isLoading.set(true);
    this.errorMessage.set(null);

    this.catalogService.getBookById(id).subscribe({
      next: b => {
        this.book.set(b);
        this.isLoading.set(false);
        this.loadLibraryEntry(b.id);
      },
      error: err => {
        this.isLoading.set(false);
        const normalized = normalizeHttpError(err);
        this.errorMessage.set(normalized.message);
      }
    });
  }

  private loadLibraryEntry(bookId: string) {
    if (!this.sessionStore.isAuthenticated()) return;

    forkJoin([this.libraryService.getUserBooks(), this.bookFilesService.getFiles()]).subscribe({
      next: ([entries, files]) => {
        const entry = entries.find(candidate => candidate.bookId === bookId) ?? null;
        this.libraryEntry.set(entry);
        this.bookFile.set(files.find(file => file.entryId === entry?.entryId) ?? null);
      },
      error: err => console.error('Could not load the library entry of the book', err)
    });
  }

  addBook(state: ReadingState) {
    if (!this.sessionStore.isAuthenticated()) {
      this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
      return;
    }

    const currentBook = this.book();
    if (!currentBook) return;

    this.isAdding.set(true);
    this.isSuccessMessage.set(null);

    this.libraryService.addBookToLibrary(currentBook.id, state).subscribe({
      next: entry => {
        this.isAdding.set(false);
        this.libraryEntry.set(entry);
        const stateName = state === 'READING' ? 'Leyendo' : state === 'READ' ? 'Leído' : 'Quiero Leer';
        this.isSuccessMessage.set(`Agregado a tu estantería "${stateName}" correctamente.`);
      },
      error: err => {
        this.isAdding.set(false);
        const normalized = normalizeHttpError(err);
        alert(normalized.message);
      }
    });
  }
}
