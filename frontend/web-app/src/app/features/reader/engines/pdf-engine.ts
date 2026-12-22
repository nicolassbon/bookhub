import {
  GlobalWorkerOptions,
  PDFDocumentLoadingTask,
  PDFDocumentProxy,
  RenderTask,
  getDocument
} from 'pdfjs-dist/legacy/build/pdf.mjs';
import {
  ReaderAppearance,
  ReaderEngine,
  ReaderOpenOptions,
  ReaderTheme,
  ReaderTocItem,
  THEME_COLORS,
  tapZone
} from '../reader-engine';

const PAGE_GAP = 8;
/** Phones refuse larger canvases. */
const MAX_CANVAS_PIXELS = 16_000_000;

const PAGE_FILTERS: Record<ReaderTheme, string> = {
  light: 'none',
  sepia: 'sepia(0.45) brightness(0.96)',
  dark: 'invert(0.9) hue-rotate(180deg)'
};

interface PageSlot {
  element: HTMLElement;
  /** Height divided by width. */
  ratio: number;
  isNear: boolean;
  task: RenderTask | null;
}

type Outline = Awaited<ReturnType<PDFDocumentProxy['getOutline']>>;

/** Continuous PDF reading that draws only the pages near the screen. */
export class PdfEngine implements ReaderEngine {
  toc: ReaderTocItem[] = [];

  private options!: ReaderOpenOptions;
  private appearance!: ReaderAppearance;
  private loading: PDFDocumentLoadingTask | null = null;
  private pdf: PDFDocumentProxy | null = null;
  private scroller!: HTMLElement;
  private slots: PageSlot[] = [];
  private visibility: IntersectionObserver | null = null;
  private resize: ResizeObserver | null = null;
  private laidOutWidth = 0;
  private place = { page: 1, offset: 0 };
  private isClosed = false;

  async open(options: ReaderOpenOptions): Promise<void> {
    this.options = options;
    this.appearance = options.appearance;
    const asset = (path: string) => new URL(`pdfjs/${path}`, document.baseURI).href;
    GlobalWorkerOptions.workerSrc = asset('pdf.worker.min.mjs');

    this.loading = getDocument({
      data: await options.file.arrayBuffer(),
      cMapUrl: asset('cmaps/'),
      iccUrl: asset('iccs/'),
      standardFontDataUrl: asset('standard_fonts/'),
      wasmUrl: asset('wasm/')
    });
    this.pdf = await this.loading.promise;
    const firstPage = await this.pdf.getPage(1);
    const { width, height } = firstPage.getViewport({ scale: 1 });
    this.toc = this.flatten(await this.pdf.getOutline(), 0);
    if (this.isClosed) return;

    this.buildPages(this.pdf.numPages, height / width);
    this.place = this.startingPlace(options.start);
    this.layout();
    this.centerHorizontally();
    this.watch();
    this.report();
  }

  turnLeft() {
    this.scroller.scrollBy({ top: -this.scroller.clientHeight * 0.9, behavior: 'smooth' });
  }

  turnRight() {
    this.scroller.scrollBy({ top: this.scroller.clientHeight * 0.9, behavior: 'smooth' });
  }

  goToFraction(fraction: number) {
    this.goToPage(this.pageAt(fraction));
  }

  setAppearance(appearance: ReaderAppearance) {
    const scaleChanged = appearance.scale !== this.appearance.scale;
    this.appearance = appearance;
    this.applyTheme();
    if (scaleChanged) {
      this.layout();
      // Enlarging is mostly a way to push the page margins off the screen.
      this.centerHorizontally();
      this.redraw();
    }
  }

  close() {
    this.isClosed = true;
    this.visibility?.disconnect();
    this.resize?.disconnect();
    this.slots.forEach(slot => this.cancel(slot));
    void this.loading?.destroy();
    this.scroller?.remove();
  }

  private buildPages(count: number, ratio: number) {
    this.scroller = document.createElement('div');
    this.scroller.className = 'pdf-scroller';
    this.scroller.tabIndex = 0;
    this.scroller.style.cssText =
      'position: absolute; inset: 0; overflow: auto; overscroll-behavior: contain; outline: none;';
    this.slots = Array.from({ length: count }, (_, index) => {
      const element = document.createElement('div');
      element.dataset['page'] = String(index + 1);
      element.style.cssText = `margin: 0 auto ${PAGE_GAP}px; background: #fff;`;
      this.scroller.append(element);
      return { element, ratio, isNear: false, task: null };
    });
    this.applyTheme();
    this.options.host.append(this.scroller);
  }

  private watch() {
    this.visibility = new IntersectionObserver(
      entries => {
        for (const entry of entries) {
          const page = Number((entry.target as HTMLElement).dataset['page']);
          this.slots[page - 1].isNear = entry.isIntersecting;
          if (entry.isIntersecting) {
            void this.draw(page);
          } else {
            this.erase(page);
          }
        }
      },
      { root: this.scroller, rootMargin: '100% 0px' }
    );
    this.slots.forEach(slot => this.visibility!.observe(slot.element));

    this.resize = new ResizeObserver(() => {
      if (this.scroller.clientWidth !== this.laidOutWidth) {
        this.layout();
        this.redraw();
      }
    });
    this.resize.observe(this.scroller);

    let isScheduled = false;
    this.scroller.addEventListener(
      'scroll',
      () => {
        if (isScheduled) return;
        isScheduled = true;
        requestAnimationFrame(() => {
          isScheduled = false;
          if (!this.isClosed) this.readPlace();
        });
      },
      { passive: true }
    );
    this.scroller.addEventListener('click', event => {
      const host = this.options.host.getBoundingClientRect();
      this.options.onTap(tapZone(event.clientX - host.left, host.width));
    });
  }

  /** Sizes every page and returns to the current place, which the new sizes have moved. */
  private layout() {
    this.laidOutWidth = this.scroller.clientWidth;
    const width = this.pageWidth();
    this.slots.forEach(slot => this.resizeSlot(slot, width));
    this.restorePlace();
  }

  private pageWidth(): number {
    const fitted = Math.min(this.scroller.clientWidth, 900);
    return Math.floor(fitted * this.appearance.scale);
  }

  private resizeSlot(slot: PageSlot, width: number) {
    slot.element.style.width = `${width}px`;
    slot.element.style.height = `${Math.round(width * slot.ratio)}px`;
  }

  private centerHorizontally() {
    this.scroller.scrollLeft = (this.scroller.scrollWidth - this.scroller.clientWidth) / 2;
  }

  private restorePlace() {
    const { element } = this.slots[this.place.page - 1];
    this.scroller.scrollTop = element.offsetTop + this.place.offset * element.offsetHeight;
  }

  private redraw() {
    this.slots.forEach((slot, index) => {
      if (slot.isNear) void this.draw(index + 1);
    });
  }

  private async draw(pageNumber: number) {
    const slot = this.slots[pageNumber - 1];
    this.cancel(slot);
    try {
      const page = await this.pdf!.getPage(pageNumber);
      if (this.isClosed || !slot.isNear) return;

      const natural = page.getViewport({ scale: 1 });
      const ratio = natural.height / natural.width;
      const width = this.pageWidth();
      if (Math.abs(ratio - slot.ratio) > 0.001) {
        slot.ratio = ratio;
        this.resizeSlot(slot, width);
        if (pageNumber <= this.place.page) this.restorePlace();
      }

      const cssScale = width / natural.width;
      const cssPixels = width * width * ratio;
      const density = Math.min(devicePixelRatio || 1, 3, Math.sqrt(MAX_CANVAS_PIXELS / cssPixels));
      const viewport = page.getViewport({ scale: cssScale * density });
      const canvas = document.createElement('canvas');
      canvas.width = Math.floor(viewport.width);
      canvas.height = Math.floor(viewport.height);
      canvas.style.cssText = 'display: block; width: 100%; height: 100%;';

      this.cancel(slot);
      const task = page.render({ canvas, viewport });
      slot.task = task;
      await task.promise;
      if (slot.task === task) {
        slot.element.replaceChildren(canvas);
      }
    } catch (error) {
      if ((error as Error)?.name !== 'RenderingCancelledException' && !this.isClosed) {
        console.error(`Could not draw page ${pageNumber}`, error);
      }
    }
  }

  private cancel(slot: PageSlot) {
    slot.task?.cancel();
    slot.task = null;
  }

  private erase(pageNumber: number) {
    const slot = this.slots[pageNumber - 1];
    this.cancel(slot);
    slot.element.replaceChildren();
  }

  private readPlace() {
    const top = this.scroller.scrollTop;
    let index = this.slots.findIndex(
      ({ element }) => element.offsetTop + element.offsetHeight + PAGE_GAP > top
    );
    index = index === -1 ? this.slots.length - 1 : index;
    const { element } = this.slots[index];
    const offset = Math.min(1, Math.max(0, (top - element.offsetTop) / element.offsetHeight));
    this.place = { page: index + 1, offset };
    this.report();
  }

  private report() {
    const total = this.slots.length;
    const { scrollTop, clientHeight, scrollHeight } = this.scroller;
    const isAtEnd = scrollTop + clientHeight >= scrollHeight - PAGE_GAP - 2;
    const { page, offset } = this.place;
    this.options.onRelocate({
      location: `page:${page}:${offset.toFixed(3)}`,
      fraction: isAtEnd ? 1 : (page - 1) / total,
      label: `Página ${isAtEnd ? total : page} de ${total}`
    });
  }

  private startingPlace(start: ReaderOpenOptions['start']): { page: number; offset: number } {
    if (start && 'fraction' in start) {
      return { page: this.pageAt(start.fraction), offset: 0 };
    }
    const match = /^page:(\d+):([\d.]+)$/.exec(start?.location ?? '');
    const page = Number(match?.[1] ?? 1);
    return page >= 1 && page <= this.slots.length
      ? { page, offset: Math.min(1, Number(match?.[2] ?? 0)) }
      : { page: 1, offset: 0 };
  }

  private pageAt(fraction: number): number {
    return Math.min(this.slots.length, Math.floor(fraction * this.slots.length + 1e-6) + 1);
  }

  private goToPage(page: number) {
    this.place = { page, offset: 0 };
    this.restorePlace();
    this.report();
  }

  private applyTheme() {
    const { theme } = this.appearance;
    this.scroller.style.background = THEME_COLORS[theme].background;
    this.slots.forEach(({ element }) => (element.style.filter = PAGE_FILTERS[theme]));
  }

  private flatten(items: Outline, depth: number): ReaderTocItem[] {
    return (items ?? []).flatMap(item => [
      {
        label: item.title.trim() || 'Sin título',
        depth,
        open: () => this.openDestination(item.dest)
      },
      ...this.flatten(item.items, depth + 1)
    ]);
  }

  private async openDestination(dest: string | unknown[] | null) {
    const explicit = typeof dest === 'string' ? await this.pdf!.getDestination(dest) : dest;
    const target = explicit?.[0];
    if (typeof target === 'number') {
      this.goToPage(target + 1);
    } else if (target) {
      const index = await this.pdf!.getPageIndex(target as Parameters<PDFDocumentProxy['getPageIndex']>[0]);
      this.goToPage(index + 1);
    }
  }
}
