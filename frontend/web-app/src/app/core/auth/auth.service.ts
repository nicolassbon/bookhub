import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, finalize, share, tap } from 'rxjs';
import { 
  LoginRequest, 
  LoginResponse, 
  RegisterRequest, 
  RegisterResponse, 
  ForgotPasswordRequest, 
  ResetPasswordRequest 
} from '../api/contracts/auth';
import { UserProfileResponse } from '../api/contracts/profile';
import { SessionStore } from './session.store';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly sessionStore = inject(SessionStore);
  private readonly baseUrl = '/api/v1';
  private refreshing: Observable<LoginResponse> | null = null;

  login(email: string, password: string): Observable<LoginResponse> {
    const body: LoginRequest = { email, password };
    return this.http.post<LoginResponse>(`${this.baseUrl}/auth/login`, body, { withCredentials: true }).pipe(
      tap(res => {
        this.sessionStore.setSession(res.accessToken, res.user);
      })
    );
  }

  register(request: RegisterRequest): Observable<RegisterResponse> {
    return this.http.post<RegisterResponse>(`${this.baseUrl}/auth/register`, request);
  }

  /** Shared while it is in flight: the server accepts each refresh token only once. */
  refreshToken(): Observable<LoginResponse> {
    this.refreshing ??= this.http.post<LoginResponse>(`${this.baseUrl}/auth/refresh`, {}, { withCredentials: true }).pipe(
      tap(res => {
        this.sessionStore.setAccessToken(res.accessToken);
      }),
      finalize(() => (this.refreshing = null)),
      share()
    );
    return this.refreshing;
  }

  logout(): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/auth/logout`, {}, { withCredentials: true }).pipe(
      tap(() => {
        this.sessionStore.clearSession();
      })
    );
  }

  getCurrentUser(): Observable<UserProfileResponse> {
    return this.http.get<UserProfileResponse>(`${this.baseUrl}/users/me`).pipe(
      tap(user => {
        this.sessionStore.setUser(user);
      })
    );
  }

  forgotPassword(email: string): Observable<void> {
    const body: ForgotPasswordRequest = { email };
    return this.http.post<void>(`${this.baseUrl}/auth/forgot-password`, body);
  }

  resetPassword(token: string, newPassword: string): Observable<void> {
    const body: ResetPasswordRequest = { token, newPassword };
    return this.http.post<void>(`${this.baseUrl}/auth/reset-password`, body);
  }
}
