import { render, screen } from '@testing-library/angular';
import { TestBed } from '@angular/core/testing';
import { ProfileComponent } from './profile';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';

describe('ProfileComponent', () => {
  it('should render profile header and form', async () => {
    const { fixture } = await render(ProfileComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    });

    const httpMock = TestBed.inject(HttpTestingController);
    const req = httpMock.expectOne('/api/v1/users/me');
    req.flush({
      userId: 'u1',
      username: 'reader',
      displayName: 'Demo Reader',
      email: 'reader@example.com',
      role: 'USER',
      bio: null,
      avatarUrl: null
    });

    fixture.detectChanges();

    expect(screen.getByText('Mi Perfil de Lector')).toBeTruthy();
    expect(screen.getByText('Demo Reader')).toBeTruthy();
    expect(screen.getByText('reader@example.com')).toBeTruthy();
  });
});
