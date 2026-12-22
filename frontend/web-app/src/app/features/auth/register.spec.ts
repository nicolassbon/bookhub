import { fireEvent, render, screen } from '@testing-library/angular';
import { TestBed } from '@angular/core/testing';
import { RegisterComponent } from './register';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('RegisterComponent', () => {
  it('should render registration fields', async () => {
    await render(RegisterComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    });

    expect(screen.getByText('Crear una Cuenta en BookHub')).toBeTruthy();
    expect(screen.getByLabelText(/Nombre de Usuario/i)).toBeTruthy();
    expect(screen.getByLabelText(/Nombre Visible/i)).toBeTruthy();
    expect(screen.getByLabelText(/Correo Electrónico/i)).toBeTruthy();
    expect(screen.getByLabelText(/Contraseña/i)).toBeTruthy();
  });

  it('should submit the username and explain a duplicate account', async () => {
    const { fixture } = await render(RegisterComponent, {
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    });
    const httpMock = TestBed.inject(HttpTestingController);
    const submit = screen.getByRole('button', { name: /registrarse/i }) as HTMLButtonElement;
    const type = (label: RegExp, value: string) => fireEvent.input(screen.getByLabelText(label), { target: { value } });

    type(/Nombre Visible/i, 'Tester');
    type(/Correo Electrónico/i, 'test@bookhub.local');
    type(/Contraseña/i, 'password123');
    type(/Nombre de Usuario/i, 'ab');
    fixture.detectChanges();
    expect(submit.disabled).toBe(true);

    type(/Nombre de Usuario/i, 'tester');
    fixture.detectChanges();
    fireEvent.click(submit);

    const req = httpMock.expectOne('/api/v1/auth/register');
    expect(req.request.body.username).toBe('tester');
    req.flush({ code: 'DUPLICATE_RESOURCE', message: 'taken' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();

    expect(screen.getByRole('alert').textContent).toContain('ya está en uso');
  });
});
