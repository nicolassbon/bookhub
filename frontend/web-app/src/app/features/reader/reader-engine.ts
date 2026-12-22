import { Injectable } from '@angular/core';
import { BookFileFormat } from '../../core/api/contracts/book-files';

export type ReaderTheme = 'light' | 'sepia' | 'dark';

export interface ReaderAppearance {
  theme: ReaderTheme;
  /** Text size for EPUB and page width for PDF; 1 is the original size. */
  scale: number;
}

export interface ReaderLocation {
  location: string;
  fraction: number;
  /** Chapter or page shown to the reader. */
  label: string;
}

export interface ReaderTocItem {
  label: string;
  depth: number;
  open(): Promise<void>;
}

export type ReaderTapZone = 'left' | 'center' | 'right';

export interface ReaderOpenOptions {
  host: HTMLElement;
  file: Blob;
  /** A saved location, or the share of the book to start from. */
  start: { location: string } | { fraction: number } | null;
  appearance: ReaderAppearance;
  onRelocate(location: ReaderLocation): void;
  onTap(zone: ReaderTapZone): void;
  onKey(key: string): void;
}

/** Shows one book format inside the reader screen. */
export interface ReaderEngine {
  readonly toc: ReaderTocItem[];
  open(options: ReaderOpenOptions): Promise<void>;
  turnLeft(): void;
  turnRight(): void;
  goToFraction(fraction: number): void;
  setAppearance(appearance: ReaderAppearance): void;
  close(): void;
}

export const THEME_COLORS: Record<ReaderTheme, { background: string; text: string; link: string }> = {
  light: { background: '#ffffff', text: '#1f1a17', link: '#8a4b38' },
  sepia: { background: '#f4ecd8', text: '#4a3a28', link: '#8a4b38' },
  dark: { background: '#15130f', text: '#cfc7ba', link: '#e0a08f' }
};

export function tapZone(x: number, width: number): ReaderTapZone {
  if (x < width * 0.3) return 'left';
  if (x > width * 0.7) return 'right';
  return 'center';
}

@Injectable({ providedIn: 'root' })
export class ReaderEngineFactory {
  /** Loads only the engine that the book needs. */
  async create(format: BookFileFormat): Promise<ReaderEngine> {
    if (format === 'PDF') {
      const { PdfEngine } = await import('./engines/pdf-engine');
      return new PdfEngine();
    }
    const { EpubEngine } = await import('./engines/epub-engine');
    return new EpubEngine();
  }
}
