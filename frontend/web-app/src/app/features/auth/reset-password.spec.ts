import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { fireEvent, render, screen } from '@testing-library/angular';
import { SessionStore } from '../../core/auth/session.store';
import { ResetPasswordComponent } from './reset-password';

describe('ResetPasswordComponent', () => {
  async function open(query: Record<string, string>) {
    const { fixture } = await render(ResetPasswordComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(query) } } }
      ]
    });
    const fill = (password: string, confirmation: string) => {
      fireEvent.input(screen.getByLabelText('Contraseña Nueva'), { target: { value: password } });
      fireEvent.input(screen.getByLabelText('Repetir Contraseña'), { target: { value: confirmation } });
      fixture.detectChanges();
    };
    const submit = () => screen.getByRole('button', { name: /guardar contraseña/i }) as HTMLButtonElement;
    return { fixture, fill, submit, httpMock: TestBed.inject(HttpTestingController) };
  }

  it('should send the token from the link and return to login', async () => {
    const { fill, submit, httpMock } = await open({ token: 'abc' });
    const session = TestBed.inject(SessionStore);
    session.setSession('old', { userId: 'u1', username: 'tester', displayName: 'Tester', role: 'USER' });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    fill('newPassword1', 'newPassword1');
    fireEvent.click(submit());
    const request = httpMock.expectOne('/api/v1/auth/reset-password');
    expect(request.request.body).toEqual({ token: 'abc', newPassword: 'newPassword1' });
    request.flush(null);

    expect(session.isAuthenticated()).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { reset: 'true' }, replaceUrl: true });
  });

  it('should block passwords that do not match', async () => {
    const { fill, submit } = await open({ token: 'abc' });
    fill('newPassword1', 'newPassword2');

    expect(submit().disabled).toBe(true);
    expect(screen.getByText('Las contraseñas no coinciden.')).toBeTruthy();
  });

  it('should offer a new link when the token is expired or already used', async () => {
    const { fixture, fill, submit, httpMock } = await open({ token: 'old' });
    fill('newPassword1', 'newPassword1');
    fireEvent.click(submit());
    httpMock
      .expectOne('/api/v1/auth/reset-password')
      .flush({ code: 'INVALID_PASSWORD_RESET_TOKEN', message: 'bad' }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();

    expect(screen.getByRole('alert').textContent).toContain('venció o ya se usó');
    expect(screen.getByRole('link', { name: /pedir otro enlace/i }).getAttribute('href')).toBe('/forgot-password');
  });

  it('should not show the form when the link has no token', async () => {
    await open({});

    expect(screen.getByRole('alert').textContent).toContain('incompleto');
    expect(screen.queryByLabelText('Contraseña Nueva')).toBeNull();
  });

  it('should keep the form usable after a temporary failure', async () => {
    const { fixture, fill, submit, httpMock } = await open({ token: 'abc' });
    fill('newPassword1', 'newPassword1');
    fireEvent.click(submit());
    httpMock
      .expectOne('/api/v1/auth/reset-password')
      .flush({ code: 'INTERNAL_ERROR', message: 'Unexpected error' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    expect(screen.getByRole('alert').textContent).toContain('Unexpected error');
    expect(submit().disabled).toBe(false);

    fireEvent.click(submit());
    expect(httpMock.expectOne('/api/v1/auth/reset-password').request.body.token).toBe('abc');
  });
});
