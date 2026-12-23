import { Component, effect, inject, signal, untracked, OnInit } from '@angular/core';
import { BookFileResponse } from '../../core/api/contracts/book-files';
import { isConnectionError } from '../../core/api/connection-error';
import { OfflineLibrary } from '../../core/offline/offline-library';
import { OfflineSync } from '../../core/offline/offline-sync';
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

  private readonly offlineLibrary = inject(OfflineLibrary);
  private readonly offlineSync = inject(OfflineSync);

  /** The server could not be reached, so only the books of this device are shown. */
  readonly isShowingDevice = signal(false);
  readonly onDevice = signal<ReadonlySet<string>>(new Set());
  /** The files of the device replaced those of the server, which were not asked for since. */
  private needsServerFiles = false;
  readonly missingCovers = signal<ReadonlySet<string>>(new Set());
  readonly files = signal<ReadonlyMap<string, BookFileResponse>>(new Map());
  readonly userBooks = signal<LibraryEntryResponse[]>([]);
  readonly isLoading = signal(true);
  readonly errorMessage = signal<string | null>(null);
  readonly activeFilter = signal<ReadingState | null>(null);

  constructor() {
    const shown = this.offlineSync.revision();
    effect(() => {
      if (this.offlineSync.revision() > shown) {
        untracked(() => this.refresh());
      }
    });
  }

  ngOnInit() {
    this.refresh();
  }

  refresh() {
    this.loadLibrary();
    this.loadFiles();
  }

  markCoverMissing(entryId: string) {
    this.missingCovers.update(missing => new Set(missing).add(entryId));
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
        // Changing the filter can also bring the server back, while the files are still those of the device.
        if (this.needsServerFiles) this.loadFiles();
        this.isShowingDevice.set(false);
        this.userBooks.set(books);
        this.isLoading.set(false);
      },
      error: err => {
        if (isConnectionError(err)) {
          void this.showDevice();
          return;
        }
        this.isLoading.set(false);
        const normalized = normalizeHttpError(err);
        this.errorMessage.set(normalized.message);
      }
    });
  }

  setFile(entryId: string, file: BookFileResponse | null) {
    // Whatever this device kept belongs to the previous file.
    void this.offlineLibrary.remove([entryId]).then(() => this.readDevice());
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
    this.needsServerFiles = false;
    this.bookFilesService.getFiles().subscribe({
      next: files => {
        this.files.set(new Map(files.map(file => [file.entryId, file])));
        void this.offlineLibrary.keepOnly(files).then(() => this.readDevice());
      },
      error: err => {
        if (!isConnectionError(err)) console.error('Could not load the book files', err);
      }
    });
  }

  private async readDevice() {
    const books = await this.offlineLibrary.list();
    this.onDevice.set(new Set(books.map(book => book.entryId)));
    return books;
  }

  private async showDevice() {
    const books = await this.readDevice();
    const filter = this.activeFilter();
    this.isShowingDevice.set(true);
    this.needsServerFiles = true;
    this.files.set(new Map(books.map(book => [book.entryId, book.file])));
    this.userBooks.set(books.map(book => book.entry).filter(entry => !filter || entry.state === filter));
    this.isLoading.set(false);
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
