import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { UpdateProfileRequest, UserProfileResponse } from '../api/contracts/profile';

@Injectable({
  providedIn: 'root'
})
export class ProfileService {
  private readonly http = inject(HttpClient);

  getProfile(): Observable<UserProfileResponse> {
    return this.http.get<UserProfileResponse>('/api/v1/users/me');
  }

  updateProfile(displayName: string): Observable<UserProfileResponse> {
    const body: UpdateProfileRequest = { displayName };
    return this.http.patch<UserProfileResponse>('/api/v1/users/me', body);
  }
}
