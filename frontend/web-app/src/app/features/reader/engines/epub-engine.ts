import 'foliate-js/view.js';
import type { FoliateRelocateDetail, FoliateTocItem, View } from 'foliate-js/view.js';
import {
  ReaderAppearance,
  ReaderEngine,
  ReaderOpenOptions,
  ReaderTocItem,
  THEME_COLORS,
  tapZone
} from '../reader-engine';

/** Paginated EPUB reading on top of foliate-js. */
export class EpubEngine implements ReaderEngine {
  toc: ReaderTocItem[] = [];
  private view: View | null = null;

  async open(options: ReaderOpenOptions): Promise<void> {
    const view = document.createElement('foliate-view') as View;
    this.view = view;
    view.style.cssText = 'display: block; width: 100%; height: 100%;';
    options.host.append(view);

    view.addEventListener('load', event => {
      const { doc } = (event as CustomEvent<{ doc: Document }>).detail;
      this.listenTo(doc, options);
    });
    view.addEventListener('relocate', event => {
      const detail = (event as CustomEvent<FoliateRelocateDetail>).detail;
      options.onRelocate({
        location: detail.cfi,
        fraction: this.fractionOf(detail),
        label: detail.tocItem?.label?.trim() ?? ''
      });
    });

    await view.open(new File([options.file], 'book.epub'));
    this.toc = this.flatten(view.book.toc ?? [], 0);

    view.renderer.setAttribute('flow', 'paginated');
    view.renderer.setAttribute('gap', '7%');
    view.renderer.setAttribute('margin', '32px');
    view.renderer.setAttribute('max-inline-size', '680px');
    view.renderer.setAttribute('max-column-count', '2');
    this.setAppearance(options.appearance);

    const start = options.start;
    await view.init({
      lastLocation: start === null ? undefined : 'location' in start ? start.location : start
    });
  }

  turnLeft() {
    void this.view?.goLeft();
  }

  turnRight() {
    void this.view?.goRight();
  }

  goToFraction(fraction: number) {
    void this.view?.goToFraction(fraction);
  }

  setAppearance(appearance: ReaderAppearance) {
    // Fixed-layout books, such as comics, have no text to restyle.
    this.view?.renderer.setStyles?.(this.styles(appearance));
  }

  close() {
    this.view?.close();
    this.view?.remove();
    this.view = null;
  }

  /** The library reports where the page starts, which never reaches the end of the book. */
  private fractionOf(detail: FoliateRelocateDetail): number {
    const isLastPage = detail.location !== undefined && detail.location.next >= detail.location.total;
    return isLastPage ? 1 : Math.min(1, Math.max(0, detail.fraction ?? 0));
  }

  private listenTo(doc: Document, options: ReaderOpenOptions) {
    doc.addEventListener('click', event => {
      const target = event.target as Element | null;
      const hasSelection = doc.getSelection()?.isCollapsed === false;
      if (target?.closest?.('a[href]') || hasSelection) return;

      // The frame is as wide as the whole chapter, so its own coordinates say nothing of the screen.
      const frame = doc.defaultView?.frameElement?.getBoundingClientRect();
      const host = options.host.getBoundingClientRect();
      options.onTap(tapZone((frame?.left ?? 0) + event.clientX - host.left, host.width));
    });
    doc.addEventListener('keydown', event => options.onKey(event.key));
  }

  private flatten(items: FoliateTocItem[], depth: number): ReaderTocItem[] {
    return items.flatMap(item => [
      {
        label: item.label?.trim() || 'Sin título',
        depth,
        open: async () => {
          await this.view?.goTo(item.href);
        }
      },
      ...this.flatten(item.subitems ?? [], depth + 1)
    ]);
  }

  private styles({ theme, scale }: ReaderAppearance): string {
    const colors = THEME_COLORS[theme];
    // Books set their own colors, usually black on white; the light theme respects them.
    const forced =
      theme === 'light'
        ? ''
        : `body, body *:not(a) { color: inherit !important; background-color: transparent !important; }`;
    return `
      html {
        color-scheme: ${theme === 'dark' ? 'dark' : 'light'};
        background: ${colors.background};
        color: ${colors.text};
        font-size: ${Math.round(scale * 100)}%;
      }
      a:any-link { color: ${colors.link} !important; }
      ${forced}
      p, li, blockquote, dd {
        line-height: 1.6;
        hyphens: auto;
        -webkit-hyphens: auto;
        widows: 2;
        orphans: 2;
      }
      pre { white-space: pre-wrap !important; }
      img, svg { max-width: 100%; }
    `;
  }
}
