import { SessionUser } from './auth';

export interface UserProfileResponse extends SessionUser {
  email: string;
  bio: string | null;
  avatarUrl: string | null;
}

export interface UpdateProfileRequest {
  displayName: string;
}
