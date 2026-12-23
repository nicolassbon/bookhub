import { HttpErrorResponse, HttpEventType } from '@angular/common/http';
import { Component, computed, inject, input, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { BookFileResponse } from '../../core/api/contracts/book-files';
import { normalizeHttpError } from '../../core/api/error-normalizer';
import { BookFilesService } from '../../core/services/book-files.service';

const MAX_SIZE_BYTES = 100 * 1024 * 1024;
const TOO_LARGE = 'El archivo supera el máximo de 100 MB.';
const UNSUPPORTED = 'Solo se pueden subir archivos EPUB o PDF.';

/** Uploads, opens, replaces and removes the digital copy of a library entry. */
@Component({
  selector: 'app-book-file-actions',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './book-file-actions.html',
  styleUrl: './book-file-actions.scss'
})
export class BookFileActionsComponent {
  private readonly bookFilesService = inject(BookFilesService);

  readonly entryId = input.required<string>();
  readonly file = input<BookFileResponse | null>(null);
  /** The book can be opened without a connection. */
  readonly isOnDevice = input(false);
  /** Leaves only what works without a connection. */
  readonly isReadOnly = input(false);
  readonly fileChange = output<BookFileResponse | null>();

  readonly uploadPercentage = signal<number | null>(null);
  readonly isRemoving = signal(false);
  readonly errorMessage = signal<string | null>(null);

  readonly isBusy = computed(() => this.uploadPercentage() !== null || this.isRemoving());
  readonly readPercentage = computed(() => Math.round((this.file()?.position?.fraction ?? 0) * 100));

  onFileSelected(event: Event) {
    const picker = event.target as HTMLInputElement;
    const selected = picker.files?.[0];
    // Lets the same file be chosen again after an error.
    picker.value = '';
    if (selected) {
      this.upload(selected);
    }
  }

  remove() {
    if (!confirm('¿Quitar el archivo? También se pierde el punto de lectura.')) return;

    this.isRemoving.set(true);
    this.errorMessage.set(null);
    this.bookFilesService.remove(this.entryId()).subscribe({
      next: () => {
        this.isRemoving.set(false);
        this.fileChange.emit(null);
      },
      error: err => {
        this.isRemoving.set(false);
        this.errorMessage.set(normalizeHttpError(err).message);
      }
    });
  }

  private upload(selected: File) {
    if (selected.size > MAX_SIZE_BYTES) {
      this.errorMessage.set(TOO_LARGE);
      return;
    }

    this.errorMessage.set(null);
    this.uploadPercentage.set(0);
    this.bookFilesService.upload(this.entryId(), selected).subscribe({
      next: event => {
        if (event.type === HttpEventType.UploadProgress && event.total) {
          this.uploadPercentage.set(Math.round((event.loaded / event.total) * 100));
        } else if (event.type === HttpEventType.Response && event.body) {
          this.uploadPercentage.set(null);
          this.fileChange.emit(event.body);
        }
      },
      error: err => {
        this.uploadPercentage.set(null);
        this.errorMessage.set(this.describe(err));
      }
    });
  }

  private describe(err: unknown): string {
    const status = err instanceof HttpErrorResponse ? err.status : null;
    if (status === 413) return TOO_LARGE;
    if (status === 415) return UNSUPPORTED;
    return normalizeHttpError(err).message;
  }
}
