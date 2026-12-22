import { render, screen } from '@testing-library/angular';
import { LoginComponent } from './login';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';

describe('LoginComponent', () => {
  it('should render login form with email and password fields', async () => {
    await render(LoginComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    });

    expect(screen.getByText('Iniciar Sesión en BookHub')).toBeTruthy();
    expect(screen.getByLabelText(/Correo Electrónico/i)).toBeTruthy();
    expect(screen.getByLabelText(/Contraseña/i)).toBeTruthy();
  });

  it('should confirm that the password was changed', async () => {
    await render(LoginComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParams: { reset: 'true' } } } }
      ]
    });

    expect(screen.getByRole('status').textContent).toContain('Tu contraseña se actualizó');
  });
});
