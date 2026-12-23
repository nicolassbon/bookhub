import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, effect, inject, signal, untracked } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { isConnectionError } from '../api/connection-error';
import { AuthService } from '../auth/auth.service';
import { SessionStore } from '../auth/session.store';
import { BookFilesService } from '../services/book-files.service';
import { OfflineLibrary, OfflinePosition } from './offline-library';

/** Recovers the session when the connection returns and sends what was read meanwhile. */
@Injectable({ providedIn: 'root' })
export class OfflineSync {
  private readonly sessionStore = inject(SessionStore);
  private readonly authService = inject(AuthService);
  private readonly bookFilesService = inject(BookFilesService);
  private readonly offlineLibrary = inject(OfflineLibrary);
  private running: Promise<void> | null = null;

  /** Grows when the connection returned or positions were sent, so that open screens can refresh. */
  readonly revision = signal(0);

  constructor() {
    effect(() => {
      const isReady = this.sessionStore.isAuthenticated() && this.sessionStore.user() !== null;
      if (isReady) {
        untracked(() => void this.sync());
      }
    });
    window.addEventListener('online', () => void this.reconnect());
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible' && this.sessionStore.isOffline()) void this.reconnect();
    });
  }

  async reconnect(): Promise<void> {
    if (this.sessionStore.isAuthenticated()) {
      await this.syncAndRefresh();
    } else if (this.sessionStore.isOffline()) {
      try {
        await firstValueFrom(this.authService.refreshToken());
      } catch (error) {
        if (!isConnectionError(error)) this.sessionStore.clearSession();
        return;
      }
      await this.syncAndRefresh();
    }
  }

  private async syncAndRefresh(): Promise<void> {
    const before = this.revision();
    await this.sync();
    if (this.revision() === before) this.revision.update(revision => revision + 1);
  }

  /** A failed sync keeps the positions pending for the next one; it never ends the session. */
  sync(): Promise<void> {
    this.running ??= this.sendPending()
      .catch(error => console.error('Could not send the reading positions', error))
      .finally(() => (this.running = null));
    return this.running;
  }

  private async sendPending(): Promise<void> {
    await this.offlineLibrary.clearOtherUsers();
    let sent = 0;
    for (const position of await this.offlineLibrary.pendingPositions()) {
      try {
        if (await this.send(position)) sent++;
      } catch (error) {
        if (isConnectionError(error)) break;
        const isGone = error instanceof HttpErrorResponse && [403, 404].includes(error.status);
        if (isGone) {
          await this.offlineLibrary.remove([position.entryId]);
        } else {
          console.error('Could not send the reading position', error);
        }
      }
    }
    if (sent > 0) this.revision.update(revision => revision + 1);
  }

  /** The most recent reading wins, whichever device it happened on. */
  private async send(position: OfflinePosition): Promise<boolean> {
    const { entryId, location, fraction, readAt } = position;
    const file = await firstValueFrom(this.bookFilesService.getFile(entryId));
    const isSameFile = file.uploadedAt === position.fileVersion;
    const isNewer = !file.position || Date.parse(readAt) > Date.parse(file.position.updatedAt);
    if (isSameFile && isNewer) {
      await firstValueFrom(this.bookFilesService.savePosition(entryId, { location, fraction }), {
        defaultValue: undefined
      });
    }
    await this.offlineLibrary.markSynced(entryId, readAt);
    return isSameFile && isNewer;
  }
}
