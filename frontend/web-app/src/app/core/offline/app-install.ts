import { Injectable, signal } from '@angular/core';

interface InstallPromptEvent extends Event {
  prompt(): Promise<unknown>;
}

/** Offers to install the app in the browsers that let a page ask for it. */
@Injectable({ providedIn: 'root' })
export class AppInstall {
  private promptEvent: InstallPromptEvent | null = null;
  readonly isAvailable = signal(false);

  constructor() {
    window.addEventListener('beforeinstallprompt', event => {
      event.preventDefault();
      this.promptEvent = event as InstallPromptEvent;
      this.isAvailable.set(true);
    });
    window.addEventListener('appinstalled', () => this.isAvailable.set(false));
  }

  async install() {
    // The browser accepts each event only once.
    this.isAvailable.set(false);
    await this.promptEvent?.prompt();
    this.promptEvent = null;
  }
}
