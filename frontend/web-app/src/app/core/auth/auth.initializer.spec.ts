import { ApplicationInitStatus } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AUTH_INITIALIZER_PROVIDER } from './auth.initializer';
import { SessionStore } from './session.store';

describe('AUTH_INITIALIZER_PROVIDER', () => {
  it('starts the app as a guest when there is no refresh cookie', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), AUTH_INITIALIZER_PROVIDER],
    });

    const initStatus = TestBed.inject(ApplicationInitStatus);
    TestBed.inject(HttpTestingController)
      .expectOne((request) => request.url.endsWith('/auth/refresh'))
      .flush(null, { status: 401, statusText: 'Unauthorized' });
    await initStatus.donePromise;

    expect(TestBed.inject(SessionStore).isInitialized()).toBe(true);
    expect(TestBed.inject(SessionStore).isAuthenticated()).toBe(false);
  });
});
