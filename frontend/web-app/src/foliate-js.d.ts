/** The part of foliate-js that the reader uses. The library ships no types. */
declare module 'foliate-js/view.js' {
  export interface FoliateTocItem {
    label: string;
    href: string;
    subitems?: FoliateTocItem[] | null;
  }

  export interface FoliateRelocateDetail {
    fraction?: number;
    cfi: string;
    tocItem?: FoliateTocItem | null;
    location?: { current: number; next: number; total: number };
  }

  export interface FoliateRenderer extends HTMLElement {
    setStyles?(css: string): void;
  }

  export class View extends HTMLElement {
    readonly book: { toc?: FoliateTocItem[] | null };
    readonly renderer: FoliateRenderer;
    open(book: File): Promise<void>;
    init(options: { lastLocation?: string | { fraction: number } }): Promise<void>;
    goTo(target: string): Promise<unknown>;
    goToFraction(fraction: number): Promise<void>;
    goLeft(): Promise<void>;
    goRight(): Promise<void>;
    close(): void;
  }
}
