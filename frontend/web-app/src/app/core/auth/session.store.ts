import { Injectable, computed, signal } from '@angular/core';
import { SessionUser } from '../api/contracts/auth';

const REMEMBERED_USER_KEY = 'bookhub.user';

@Injectable({
  providedIn: 'root'
})
export class SessionStore {
  readonly accessToken = signal<string | null>(null);
  readonly user = signal<SessionUser | null>(null);
  readonly isInitialized = signal<boolean>(false);

  readonly isAuthenticated = computed(() => this.accessToken() !== null);
  /** Known user without a token: enough to read the books kept on this device, nothing else. */
  readonly isOffline = computed(() => this.user() !== null && this.accessToken() === null);

  setSession(token: string, user: SessionUser) {
    this.accessToken.set(token);
    this.setUser(user);
    this.isInitialized.set(true);
  }

  setAccessToken(token: string) {
    this.accessToken.set(token);
  }

  setUser(user: SessionUser) {
    this.user.set(user);
    this.remember(user);
  }

  /** Continues as the last user of this device while the server cannot be reached. */
  resumeOffline(): boolean {
    const user = this.rememberedUser();
    if (!user) return false;
    this.accessToken.set(null);
    this.user.set(user);
    this.isInitialized.set(true);
    return true;
  }

  clearSession() {
    this.accessToken.set(null);
    this.user.set(null);
    this.isInitialized.set(true);
    try {
      localStorage.removeItem(REMEMBERED_USER_KEY);
    } catch {
      // Without storage there is nothing to forget.
    }
  }

  markInitialized() {
    this.isInitialized.set(true);
  }

  private remember({ userId, username, displayName, role }: SessionUser) {
    try {
      localStorage.setItem(REMEMBERED_USER_KEY, JSON.stringify({ userId, username, displayName, role }));
    } catch {
      // Private browsing can refuse storage; only offline reading is lost.
    }
  }

  private rememberedUser(): SessionUser | null {
    try {
      const user = JSON.parse(localStorage.getItem(REMEMBERED_USER_KEY) ?? 'null') as SessionUser | null;
      return typeof user?.userId === 'string' ? user : null;
    } catch {
      return null;
    }
  }
}
