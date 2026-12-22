export interface NotificationResponse {
  id: string;
  type: 'SYSTEM' | 'GOAL_PROGRESS' | 'GOAL_ACHIEVED' | 'REVIEW_CREATED';
  title: string;
  message: string;
  payload: string | null;
  status: 'UNREAD' | 'READ';
  createdAt: string;
  readAt: string | null;
}
