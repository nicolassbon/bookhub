export interface ReviewResponse {
  id: string;
  userId: string;
  bookId: string;
  rating: number;
  content: string | null;
  status: 'VISIBLE' | 'HIDDEN' | 'FLAGGED';
  createdAt: string;
  updatedAt?: string;
}

export interface CreateReviewRequest {
  bookId: string;
  rating: number;
  content: string;
}

export interface UpdateReviewRequest {
  rating: number;
  content: string;
}
