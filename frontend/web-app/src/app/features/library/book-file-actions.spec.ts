import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { fireEvent, render, screen } from '@testing-library/angular';
import { BookFileResponse } from '../../core/api/contracts/book-files';
import { BookFileActionsComponent } from './book-file-actions';

const stored: BookFileResponse = {
  entryId: 'e1',
  format: 'EPUB',
  fileName: 'rayuela.epub',
  sizeBytes: 10,
  uploadedAt: '2026-12-22T18:00:00Z',
  position: { location: 'x', fraction: 0.42, updatedAt: '2026-12-22T18:00:00Z' }
};

describe('BookFileActionsComponent', () => {
  async function setup(file: BookFileResponse | null) {
    const fileChange = vi.fn();
    const view = await render(BookFileActionsComponent, {
      inputs: { entryId: 'e1', file },
      on: { fileChange },
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    });
    return { ...view, fileChange, httpMock: TestBed.inject(HttpTestingController) };
  }

  function pick(label: string, file: File) {
    fireEvent.change(screen.getByLabelText(label), { target: { files: [file] } });
  }

  it('uploads the chosen file and hands over the result', async () => {
    const { httpMock, fileChange } = await setup(null);

    pick('Subir EPUB o PDF', new File(['x'], 'rayuela.epub'));
    const request = httpMock.expectOne({ method: 'PUT', url: '/api/v1/library/books/e1/file' });
    expect((request.request.body as FormData).get('file')).toBeInstanceOf(File);
    request.flush(stored);

    expect(fileChange).toHaveBeenCalledWith(stored);
  });

  it('refuses files over the limit without sending them', async () => {
    const { httpMock, fixture } = await setup(null);
    const huge = new File(['x'], 'huge.pdf');
    Object.defineProperty(huge, 'size', { value: 100 * 1024 * 1024 + 1 });

    pick('Subir EPUB o PDF', huge);
    fixture.detectChanges();

    httpMock.expectNone('/api/v1/library/books/e1/file');
    expect(screen.getByRole('alert').textContent).toContain('100 MB');
  });

  it('explains which formats are accepted', async () => {
    const { httpMock, fixture } = await setup(null);

    pick('Subir EPUB o PDF', new File(['x'], 'notes.txt'));
    httpMock
      .expectOne('/api/v1/library/books/e1/file')
      .flush({ message: 'nope' }, { status: 415, statusText: 'Unsupported Media Type' });
    fixture.detectChanges();

    expect(screen.getByRole('alert').textContent).toContain('EPUB o PDF');
    expect(screen.getByLabelText('Subir EPUB o PDF')).toBeTruthy();
  });

  it('links to the reader and removes the file after confirming', async () => {
    const { httpMock, fileChange } = await setup(stored);
    expect(screen.getByRole('link', { name: 'Seguir leyendo' }).getAttribute('href')).toBe('/library/e1/read');
    expect(screen.getByText('EPUB · 42%')).toBeTruthy();

    const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
    fireEvent.click(screen.getByRole('button', { name: 'Quitar archivo' }));
    httpMock.expectNone('/api/v1/library/books/e1/file');
    fireEvent.click(screen.getByRole('button', { name: 'Quitar archivo' }));
    httpMock.expectOne({ method: 'DELETE', url: '/api/v1/library/books/e1/file' }).flush(null);

    expect(fileChange).toHaveBeenCalledWith(null);
    confirm.mockRestore();
  });
});
