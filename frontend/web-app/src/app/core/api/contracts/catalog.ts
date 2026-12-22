export interface BookSummary {
  id: string;
  title: string;
  authorName: string | null;
  coverUrl: string | null;
}

export interface BookDetail extends BookSummary {
  isbn13: string | null;
  sourceReference: string | null;
  publishedYear: number | null;
}
