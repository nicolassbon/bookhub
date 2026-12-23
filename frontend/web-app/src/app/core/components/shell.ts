import { Component, inject, signal } from '@angular/core';
import { RouterOutlet, RouterLink, RouterLinkActive, Router } from '@angular/router';
import { SessionStore } from '../auth/session.store';
import { AppInstall } from '../offline/app-install';
import { OfflineLibrary } from '../offline/offline-library';
import { AuthService } from '../auth/auth.service';

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './shell.html',
  styleUrl: './shell.scss'
})
export class ShellComponent {
  readonly sessionStore = inject(SessionStore);
  readonly appInstall = inject(AppInstall);
  private readonly offlineLibrary = inject(OfflineLibrary);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  readonly isMenuOpen = signal(false);

  toggleMenu() {
    this.isMenuOpen.update(open => !open);
  }

  closeMenu() {
    this.isMenuOpen.set(false);
  }

  onLogout() {
    this.authService.logout().subscribe({
      next: () => {
        void this.offlineLibrary.clear();
        this.closeMenu();
        this.router.navigate(['/login']);
      }
    });
  }
}
