import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { fireEvent, render, screen } from '@testing-library/angular';
import { ForgotPasswordComponent } from './forgot-password';

describe('ForgotPasswordComponent', () => {
  async function submitEmail() {
    const { fixture } = await render(ForgotPasswordComponent, {
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    });
    fireEvent.input(screen.getByLabelText(/Correo Electrónico/i), { target: { value: 'test@bookhub.local' } });
    fixture.detectChanges();
    fireEvent.click(screen.getByRole('button', { name: /enviar enlace/i }));
    const request = TestBed.inject(HttpTestingController).expectOne('/api/v1/auth/forgot-password');
    return { fixture, request };
  }

  it('should request the link without revealing whether the account exists', async () => {
    const { fixture, request } = await submitEmail();
    expect(request.request.body).toEqual({ email: 'test@bookhub.local' });
    request.flush(null);
    fixture.detectChanges();

    expect(screen.getByRole('status').textContent).toContain('Si existe una cuenta');
    expect(screen.queryByRole('button', { name: /enviar enlace/i })).toBeNull();
  });

  it('should explain the rate limit and let the user try again', async () => {
    const { fixture, request } = await submitEmail();
    request.flush({ code: 'RATE_LIMIT_EXCEEDED', message: 'slow down' }, { status: 429, statusText: 'Too Many Requests' });
    fixture.detectChanges();

    expect(screen.getByRole('alert').textContent).toContain('Demasiados intentos');
    expect((screen.getByRole('button', { name: /enviar enlace/i }) as HTMLButtonElement).disabled).toBe(false);
  });
});
