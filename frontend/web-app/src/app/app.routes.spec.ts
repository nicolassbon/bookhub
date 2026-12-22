import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';
import { SessionStore } from './core/auth/session.store';

describe('password recovery routes', () => {
  async function visit(url: string, signedIn: boolean) {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter(routes)]
    });
    if (signedIn) {
      TestBed.inject(SessionStore).setSession('token', {
        userId: 'u1',
        username: 'tester',
        displayName: 'Tester',
        role: 'USER'
      });
    }
    const harness = await RouterTestingHarness.create(url);
    return { heading: harness.routeNativeElement?.querySelector('h2')?.textContent, url: TestBed.inject(Router).url };
  }

  it('should show the request screen to guests', async () => {
    expect((await visit('/forgot-password', false)).heading).toBe('Recuperar Contraseña');
  });

  it('should send signed-in users away from the request screen', async () => {
    expect((await visit('/forgot-password', true)).url).toBe('/');
  });

  it.each([false, true])('should open the emailed link (signed in: %s)', async signedIn => {
    expect((await visit('/reset-password?token=abc', signedIn)).heading).toBe('Elegir Contraseña Nueva');
  });
});
