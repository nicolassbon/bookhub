import { Component, inject, signal, OnInit } from '@angular/core';
import { BookFileResponse } from '../../core/api/contracts/book-files';
import { BookFilesService } from '../../core/services/book-files.service';
import { BookFileActionsComponent } from './book-file-actions';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { LibraryService } from '../../core/services/library.service';
import { LibraryEntryResponse, ReadingState } from '../../core/api/contracts/library';
import { LoadingStateComponent } from '../shared/components/loading';
import { EmptyStateComponent } from '../shared/components/empty';
import { ErrorStateComponent } from '../shared/components/error';
import { normalizeHttpError } from '../../core/api/error-normalizer';

@Component({
  selector: 'app-library-list',
  standalone: true,
  imports: [
    ReactiveFormsModule, 
    RouterLink, 
    LoadingStateComponent, 
    EmptyStateComponent, 
    ErrorStateComponent,
    BookFileActionsComponent
  ],
  templateUrl: './library-list.html',
  styleUrl: './library-list.scss'
})
export class LibraryListComponent implements OnInit {
  private readonly libraryService = inject(LibraryService);

  private readonly bookFilesService = inject(BookFilesService);

  readonly files = signal<ReadonlyMap<string, BookFileResponse>>(new Map());
  readonly userBooks = signal<LibraryEntryResponse[]>([]);
  readonly isLoading = signal(true);
  readonly errorMessage = signal<string | null>(null);
  readonly activeFilter = signal<ReadingState | null>(null);

  ngOnInit() {
    this.loadLibrary();
    this.loadFiles();
  }

  setFilter(filter: ReadingState | null) {
    this.activeFilter.set(filter);
    this.loadLibrary();
  }

  loadLibrary() {
    this.isLoading.set(true);
    this.errorMessage.set(null);

    const filter = this.activeFilter() || undefined;

    this.libraryService.getUserBooks(filter).subscribe({
      next: books => {
        this.userBooks.set(books);
        this.isLoading.set(false);
      },
      error: err => {
        this.isLoading.set(false);
        const normalized = normalizeHttpError(err);
        this.errorMessage.set(normalized.message);
      }
    });
  }

  setFile(entryId: string, file: BookFileResponse | null) {
    this.files.update(current => {
      const next = new Map(current);
      if (file) {
        next.set(entryId, file);
      } else {
        next.delete(entryId);
      }
      return next;
    });
  }

  /** Kept apart from the library itself, which stays usable when the files cannot be listed. */
  private loadFiles() {
    this.bookFilesService.getFiles().subscribe({
      next: files => this.files.set(new Map(files.map(file => [file.entryId, file]))),
      error: err => console.error('Could not load the book files', err)
    });
  }

  updateProgress(entryId: string, pageVal: string) {
    const page = parseInt(pageVal, 10);
    if (isNaN(page) || page < 0) return;

    this.libraryService.updateReadingProgress(entryId, page).subscribe({
      next: updated => {
        this.userBooks.update(list =>
          list.map(item =>
            item.entryId === entryId
              ? {
                  ...item,
                  state: updated.readingState,
                  progress: { pagesRead: updated.pagesRead, percentage: updated.completionPercentage }
                }
              : item
          )
        );
      },
      error: err => {
        const normalized = normalizeHttpError(err);
        alert(normalized.message);
      }
    });
  }
}
