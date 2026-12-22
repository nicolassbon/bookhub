import { Component, inject, signal, OnInit } from '@angular/core';
import { ReactiveFormsModule, FormBuilder } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subscription, debounceTime, distinctUntilChanged } from 'rxjs';
import { CATALOG_PAGE_SIZE, CatalogService, MIN_QUERY_LENGTH } from '../../core/services/catalog.service';
import { BookSummary } from '../../core/api/contracts/catalog';
import { LoadingStateComponent } from '../shared/components/loading';
import { EmptyStateComponent } from '../shared/components/empty';
import { ErrorStateComponent } from '../shared/components/error';
import { normalizeHttpError } from '../../core/api/error-normalizer';

@Component({
  selector: 'app-catalog-search',
  standalone: true,
  imports: [
    ReactiveFormsModule, 
    RouterLink, 
    LoadingStateComponent, 
    EmptyStateComponent, 
    ErrorStateComponent
  ],
  templateUrl: './catalog-search.html',
  styleUrl: './catalog-search.scss'
})
export class CatalogSearchComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly catalogService = inject(CatalogService);

  private pendingSearch?: Subscription;
  private lastOffset = 0;

  readonly books = signal<BookSummary[]>([]);
  readonly isLoading = signal<boolean>(true);
  readonly errorMessage = signal<string | null>(null);
  readonly isQueryTooShort = signal<boolean>(false);
  readonly hasMorePages = signal<boolean>(false);

  readonly searchForm = this.fb.group({
    query: ['']
  });

  ngOnInit() {
    this.loadBooks();

    this.searchForm.get('query')?.valueChanges.pipe(
      debounceTime(350),
      distinctUntilChanged()
    ).subscribe(() => this.loadBooks());
  }

  onSearch() {
    this.loadBooks();
  }

  loadBooks(offset = 0) {
    // Only the latest request counts: a superseded one must not append or overwrite books.
    this.pendingSearch?.unsubscribe();
    this.lastOffset = offset;
    this.errorMessage.set(null);

    const query = (this.searchForm.get('query')?.value || '').trim();
    this.isQueryTooShort.set(query.length > 0 && query.length < MIN_QUERY_LENGTH);
    if (this.isQueryTooShort()) {
      this.isLoading.set(false);
      return;
    }

    this.isLoading.set(true);

    this.pendingSearch = this.catalogService.searchBooks(query, CATALOG_PAGE_SIZE, offset).subscribe({
      next: page => {
        this.isLoading.set(false);
        this.books.update(previous => (offset === 0 ? page : [...previous, ...page]));
        // The API returns a plain list without totals: a full page means there may be more.
        this.hasMorePages.set(page.length === CATALOG_PAGE_SIZE);
      },
      error: err => {
        this.isLoading.set(false);
        const normalized = normalizeHttpError(err);
        this.errorMessage.set(normalized.message);
      }
    });
  }

  retry() {
    this.loadBooks(this.lastOffset);
  }

  loadMore() {
    this.loadBooks(this.books().length);
  }
}
