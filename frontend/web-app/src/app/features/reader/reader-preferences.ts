import { Injectable } from '@angular/core';
import { BookFileFormat } from '../../core/api/contracts/book-files';
import { ReaderAppearance, ReaderTheme } from './reader-engine';

export const MIN_SCALE = 0.7;
export const MAX_SCALE = 3;

const STORAGE_KEY = 'bookhub.reader';
const THEMES: ReaderTheme[] = ['light', 'sepia', 'dark'];

interface StoredPreferences {
  theme?: ReaderTheme;
  scale?: Partial<Record<BookFileFormat, number>>;
}

/** Remembers on this device how the user likes to read; text and page sizes are separate. */
@Injectable({ providedIn: 'root' })
export class ReaderPreferences {
  load(format: BookFileFormat): ReaderAppearance {
    const { theme, scale } = this.read();
    const saved = scale?.[format];
    return {
      theme: theme && THEMES.includes(theme) ? theme : 'light',
      scale: typeof saved === 'number' && saved >= MIN_SCALE && saved <= MAX_SCALE ? saved : 1
    };
  }

  save(format: BookFileFormat, appearance: ReaderAppearance) {
    const stored: StoredPreferences = {
      theme: appearance.theme,
      scale: { ...this.read().scale, [format]: appearance.scale }
    };
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(stored));
    } catch {
      // Private browsing can refuse storage; the choice then lasts until the reader closes.
    }
  }

  private read(): StoredPreferences {
    try {
      return JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '{}') ?? {};
    } catch {
      return {};
    }
  }
}
