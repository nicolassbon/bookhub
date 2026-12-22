export type GoalStatus = 'IN_PROGRESS' | 'ACHIEVED' | 'MISSED';

export interface YearlyGoalResponse {
  goalId: string;
  year: number;
  targetBooks: number;
  completedBooks: number;
  status: GoalStatus;
  progressPercentage: number | null;
}

export interface UpdateYearlyGoalRequest {
  year: number;
  targetBooks: number;
}
