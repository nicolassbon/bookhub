export type ReadingState = 'WANT_TO_READ' | 'READING' | 'READ';

export interface LibraryBook {
  title: string;
  coverUrl: string | null;
  pageCount: number | null;
}

export interface ReadingProgress {
  pagesRead: number;
  /** Null when the page count of the book is unknown. */
  percentage: number | null;
}

export interface LibraryEntryResponse {
  entryId: string;
  userId: string;
  bookId: string;
  book: LibraryBook;
  state: ReadingState;
  progress: ReadingProgress;
  startedAt: string | null;
  finishedAt: string | null;
  addedAt: string;
}

export interface AddBookToLibraryRequest {
  bookId: string;
  initialState: ReadingState;
}

export interface UpdateProgressRequest {
  pagesRead: number;
}

export interface UpdateProgressResponse {
  entryId: string;
  pagesRead: number;
  completionPercentage: number | null;
  readingState: ReadingState;
}
