import { HttpEventType } from '@angular/common/http';
import {
  AfterViewInit,
  Component,
  ElementRef,
  OnDestroy,
  computed,
  inject,
  signal,
  viewChild
} from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { Subject, firstValueFrom, filter, forkJoin, takeUntil, tap } from 'rxjs';
import { BookFileResponse } from '../../core/api/contracts/book-files';
import { LibraryEntryResponse } from '../../core/api/contracts/library';
import { isConnectionError } from '../../core/api/connection-error';
import { normalizeHttpError } from '../../core/api/error-normalizer';
import { OfflineLibrary } from '../../core/offline/offline-library';
import { BookFilesService } from '../../core/services/book-files.service';
import { LibraryService } from '../../core/services/library.service';
import {
  ReaderAppearance,
  ReaderEngine,
  ReaderEngineFactory,
  ReaderLocation,
  ReaderTapZone,
  ReaderTheme,
  ReaderTocItem,
  THEME_COLORS
} from './reader-engine';
import { MAX_SCALE, MIN_SCALE, ReaderPreferences } from './reader-preferences';

const SAVE_DELAY_MS = 1500;
const SCALE_STEP = 0.1;

interface LoadedBook {
  entry: LibraryEntryResponse;
  file: BookFileResponse;
  content: Blob;
}

type Panel = 'toc' | 'appearance';

@Component({
  selector: 'app-reader',
  standalone: true,
  templateUrl: './reader.html',
  styleUrl: './reader.scss',
  host: {
    '[attr.data-theme]': 'appearance().theme',
    '[style.background]': 'background()',
    '(document:visibilitychange)': 'onVisibilityChange()',
    '(window:keydown)': 'onKey($event.key)'
  }
})
export class ReaderComponent implements AfterViewInit, OnDestroy {
  private readonly router = inject(Router);
  private readonly bookFilesService = inject(BookFilesService);
  private readonly offlineLibrary = inject(OfflineLibrary);
  private readonly libraryService = inject(LibraryService);
  private readonly engines = inject(ReaderEngineFactory);
  private readonly preferences = inject(ReaderPreferences);
  private readonly entryId = inject(ActivatedRoute).snapshot.paramMap.get('entryId')!;

  private readonly stage = viewChild.required<ElementRef<HTMLElement>>('stage');
  private readonly destroyed = new Subject<void>();

  private engine: ReaderEngine | null = null;
  private file: BookFileResponse | null = null;
  private savedLocation: string | null = null;
  private isDestroyed = false;
  private saveTimer: ReturnType<typeof setTimeout> | undefined;

  readonly themes: { value: ReaderTheme; label: string }[] = [
    { value: 'light', label: 'Claro' },
    { value: 'sepia', label: 'Sepia' },
    { value: 'dark', label: 'Oscuro' }
  ];

  readonly entry = signal<LibraryEntryResponse | null>(null);
  readonly isLoading = signal(true);
  readonly downloadPercentage = signal<number | null>(null);
  readonly errorMessage = signal<string | null>(null);
  readonly areControlsVisible = signal(true);
  readonly openPanel = signal<Panel | null>(null);
  readonly toc = signal<ReaderTocItem[]>([]);
  readonly position = signal<ReaderLocation | null>(null);
  readonly appearance = signal<ReaderAppearance>({ theme: 'light', scale: 1 });
  readonly isPdf = signal(false);

  readonly percentage = computed(() => Math.round((this.position()?.fraction ?? 0) * 100));
  readonly scalePercentage = computed(() => Math.round(this.appearance().scale * 100));
  readonly background = computed(() => THEME_COLORS[this.appearance().theme].background);
  readonly canShrink = computed(() => this.appearance().scale > MIN_SCALE + 0.01);
  readonly canGrow = computed(() => this.appearance().scale < MAX_SCALE - 0.01);
  readonly canFinish = computed(
    () => this.position()?.fraction === 1 && this.entry()?.state !== 'READ'
  );

  ngAfterViewInit() {
    void this.start();
  }

  ngOnDestroy() {
    this.savePosition();
    this.isDestroyed = true;
    this.destroyed.next();
    this.engine?.close();
  }

  async start() {
    this.isLoading.set(true);
    this.errorMessage.set(null);
    try {
      const { entry, file, content } = await this.load();
      this.entry.set(entry);
      this.file = file;
      await this.openBook(entry, file, content);
    } catch (error) {
      if (this.isDestroyed) return;
      this.isLoading.set(false);
      this.errorMessage.set(
        isConnectionError(error)
          ? 'No hay conexión y este libro no está guardado en este dispositivo.'
          : normalizeHttpError(error).message
      );
    }
  }

  onTap(zone: ReaderTapZone) {
    if (this.openPanel()) {
      this.openPanel.set(null);
    } else if (zone === 'center') {
      this.areControlsVisible.update(visible => !visible);
    } else {
      this.turn(zone);
    }
  }

  onKey(key: string) {
    if (key === 'Escape') {
      this.openPanel.set(null);
    } else if (!this.openPanel() && (key === 'ArrowLeft' || key === 'PageUp')) {
      this.turn('left');
    } else if (!this.openPanel() && (key === 'ArrowRight' || key === 'PageDown')) {
      this.turn('right');
    }
  }

  togglePanel(panel: Panel) {
    this.openPanel.update(current => (current === panel ? null : panel));
  }

  async openChapter(item: ReaderTocItem) {
    this.openPanel.set(null);
    this.areControlsVisible.set(false);
    await item.open();
  }

  goTo(value: string) {
    this.engine?.goToFraction(Number(value) / 100);
  }

  setTheme(theme: ReaderTheme) {
    this.changeAppearance({ ...this.appearance(), theme });
  }

  changeScale(direction: 1 | -1) {
    const next = Math.round((this.appearance().scale + direction * SCALE_STEP) * 10) / 10;
    this.changeAppearance({
      ...this.appearance(),
      scale: Math.min(MAX_SCALE, Math.max(MIN_SCALE, next))
    });
  }

  finish() {
    this.libraryService.updateReadingState(this.entryId, 'READ').subscribe({
      next: entry => this.entry.set(entry),
      error: err =>
        alert(
          isConnectionError(err)
            ? 'Necesitás conexión para marcar el libro como leído.'
            : normalizeHttpError(err).message
        )
    });
  }

  leave() {
    void this.router.navigate(['/library']);
  }

  onVisibilityChange() {
    // A phone can discard the page at any moment after the user switches apps.
    if (document.visibilityState === 'hidden') {
      this.savePosition();
    }
  }

  /** Prefers the copy of this device, and falls back to it entirely when the server is out of reach. */
  private async load(): Promise<LoadedBook> {
    const remote = firstValueFrom(
      forkJoin({
        entry: this.libraryService.getEntry(this.entryId),
        file: this.bookFilesService.getFile(this.entryId)
      }).pipe(takeUntil(this.destroyed))
    );
    try {
      const { entry, file } = await remote;
      this.showFormat(file);
      const stored = await this.offlineLibrary.get(this.entryId);
      const current = stored?.book.file.uploadedAt === file.uploadedAt ? stored : null;
      const content = current?.content ?? (await this.download());
      await this.offlineLibrary.save(entry, file, current ? null : content);
      return { entry, file: await this.withLatestPosition(file), content };
    } catch (error) {
      const stored = isConnectionError(error) ? await this.offlineLibrary.get(this.entryId) : null;
      if (!stored) throw error;
      const { entry, file } = stored.book;
      this.showFormat(file);
      return { entry, file: await this.withLatestPosition(file), content: stored.content };
    }
  }

  private showFormat(file: BookFileResponse) {
    this.isPdf.set(file.format === 'PDF');
    this.appearance.set(this.preferences.load(file.format));
  }

  /** What was read on this device may not have reached the server yet. */
  private async withLatestPosition(file: BookFileResponse): Promise<BookFileResponse> {
    const local = await this.offlineLibrary.position(this.entryId);
    if (!local || local.fileVersion !== file.uploadedAt) return file;
    const { location, fraction, readAt } = local;
    const isNewer = !file.position || Date.parse(readAt) > Date.parse(file.position.updatedAt);
    return isNewer ? { ...file, position: { location, fraction, updatedAt: readAt } } : file;
  }

  private async download(): Promise<Blob> {
    const response = await firstValueFrom(
      this.bookFilesService.download(this.entryId).pipe(
        takeUntil(this.destroyed),
        tap(event => {
          if (event.type === HttpEventType.DownloadProgress && event.total) {
            this.downloadPercentage.set(Math.round((event.loaded / event.total) * 100));
          }
        }),
        filter(event => event.type === HttpEventType.Response)
      )
    );
    return response.body!;
  }

  private async openBook(entry: LibraryEntryResponse, file: BookFileResponse, content: Blob) {
    try {
      const engine = await this.engines.create(file.format);
      if (this.isDestroyed) return;
      this.engine = engine;
      await engine.open({
        host: this.stage().nativeElement,
        file: content,
        start: this.startingPoint(entry, file),
        appearance: this.appearance(),
        onRelocate: location => this.onRelocate(location),
        onTap: zone => this.onTap(zone),
        onKey: key => this.onKey(key)
      });
      this.savedLocation = this.position()?.location ?? null;
      this.toc.set(engine.toc);
      // Someone coming back wants the text, which the controls partly cover.
      this.areControlsVisible.set(file.position === null);
      this.isLoading.set(false);
    } catch (error) {
      if (this.isDestroyed) return;
      console.error('Could not open the book', error);
      this.engine?.close();
      this.engine = null;
      this.isLoading.set(false);
      this.errorMessage.set('No se pudo abrir el archivo. Puede estar dañado o protegido.');
    }
  }

  /** Without a saved position, picks up the progress the user already registered by hand. */
  private startingPoint(entry: LibraryEntryResponse, file: BookFileResponse) {
    if (file.position) return { location: file.position.location };
    const percentage = entry.progress.percentage ?? 0;
    return percentage > 0 && percentage < 100 ? { fraction: percentage / 100 } : null;
  }

  private turn(side: 'left' | 'right') {
    this.areControlsVisible.set(false);
    if (side === 'left') {
      this.engine?.turnLeft();
    } else {
      this.engine?.turnRight();
    }
  }

  private changeAppearance(appearance: ReaderAppearance) {
    this.appearance.set(appearance);
    this.engine?.setAppearance(appearance);
    if (this.file) {
      this.preferences.save(this.file.format, appearance);
    }
  }

  private onRelocate(location: ReaderLocation) {
    this.position.set(location);
    if (this.isLoading()) return;
    clearTimeout(this.saveTimer);
    this.saveTimer = setTimeout(() => this.savePosition(), SAVE_DELAY_MS);
  }

  private savePosition() {
    clearTimeout(this.saveTimer);
    const position = this.position();
    if (this.isLoading() || !position || position.location === this.savedLocation) return;

    const { location, fraction } = position;
    const previous = this.savedLocation;
    const readAt = new Date().toISOString();
    this.savedLocation = location;
    const kept = this.offlineLibrary.savePosition({
      entryId: this.entryId,
      fileVersion: this.file!.uploadedAt,
      location,
      fraction,
      readAt,
      isSynced: false
    });
    this.bookFilesService
      .savePosition(this.entryId, { location, fraction })
      .subscribe({
        next: () => void kept.then(() => this.offlineLibrary.markSynced(this.entryId, readAt)),
        error: err => {
          // Leaves it pending, so the next page turn tries again.
          this.savedLocation = previous;
          console.error('Could not save the reading position', err);
        }
      });
  }
}
