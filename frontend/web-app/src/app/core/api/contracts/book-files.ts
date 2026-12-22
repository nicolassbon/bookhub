export type BookFileFormat = 'EPUB' | 'PDF';

export interface ReadingPosition {
  /** Written and understood only by the reader engine of the format. */
  location: string;
  /** Share of the book already read, from 0 to 1. */
  fraction: number;
  updatedAt: string;
}

export interface BookFileResponse {
  entryId: string;
  format: BookFileFormat;
  fileName: string;
  sizeBytes: number;
  uploadedAt: string;
  position: ReadingPosition | null;
}

export interface SaveReadingPositionRequest {
  location: string;
  fraction: number;
}
