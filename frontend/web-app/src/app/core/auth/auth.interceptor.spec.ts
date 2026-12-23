import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { authInterceptor } from './auth.interceptor';
import { SessionStore } from './session.store';
import { SessionUser } from '../api/contracts/auth';
import { Router } from '@angular/router';

describe('authInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let sessionStore: SessionStore;
  let router: Router;

  const mockUser: SessionUser = {
    userId: 'u1',
    username: 'tester',
    displayName: 'Tester',
    role: 'USER'
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        SessionStore,
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting()
      ]
    });

    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
    sessionStore = TestBed.inject(SessionStore);
    router = TestBed.inject(Router);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should attach Bearer token to protected request when authenticated', () => {
    sessionStore.setSession('token-abc', mockUser);

    http.get('/api/v1/library/me/books').subscribe();

    const req = httpMock.expectOne('/api/v1/library/me/books');
    expect(req.request.headers.get('Authorization')).toBe('Bearer token-abc');
  });

  it('should not attach Bearer token to login request', () => {
    sessionStore.setSession('token-abc', mockUser);

    http.post('/api/v1/auth/login', { email: 'a', password: 'b' }).subscribe();

    const req = httpMock.expectOne('/api/v1/auth/login');
    expect(req.request.headers.has('Authorization')).toBe(false);
  });

  describe('when the token expired', () => {
    const settled: string[] = [];

    function requestTwice() {
      settled.length = 0;
      sessionStore.setSession('expired', mockUser);
      for (const url of ['/api/v1/a', '/api/v1/b']) {
        http.get(url).subscribe({ next: () => settled.push('ok'), error: err => settled.push(`${err.status}`) });
      }
      for (const url of ['/api/v1/a', '/api/v1/b']) {
        httpMock.expectOne(url).flush(null, { status: 401, statusText: 'Unauthorized' });
      }
      return httpMock.expectOne('/api/v1/auth/refresh');
    }

    it('should renew it once and repeat every request', () => {
      requestTwice().flush({ accessToken: 'fresh', expiresIn: 900, user: mockUser });

      for (const url of ['/api/v1/a', '/api/v1/b']) {
        const repeated = httpMock.expectOne(url);
        expect(repeated.request.headers.get('Authorization')).toBe('Bearer fresh');
        repeated.flush({});
      }
      expect(settled).toEqual(['ok', 'ok']);
    });

    it('should fail every waiting request and keep the session when the connection drops', () => {
      requestTwice().flush(null, { status: 503, statusText: 'Unavailable' });

      expect(settled).toEqual(['503', '503']);
      expect(sessionStore.user()).toEqual(mockUser);
    });

    it('should end the session when the renewal is rejected', () => {
      const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
      requestTwice().flush(null, { status: 401, statusText: 'Unauthorized' });

      expect(settled).toEqual(['401', '401']);
      expect(sessionStore.user()).toBeNull();
      expect(navigate).toHaveBeenCalledWith(['/login']);
    });
  });
});
