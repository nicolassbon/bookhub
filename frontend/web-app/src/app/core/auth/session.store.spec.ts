import { SessionStore } from './session.store';
import { SessionUser } from '../api/contracts/auth';

describe('SessionStore', () => {
  let store: SessionStore;

  const mockUser: SessionUser = {
    userId: 'u1',
    username: 'tester',
    displayName: 'Tester',
    role: 'USER'
  };

  beforeEach(() => {
    store = new SessionStore();
  });

  it('should start unauthenticated', () => {
    expect(store.isAuthenticated()).toBe(false);
    expect(store.user()).toBeNull();
    expect(store.accessToken()).toBeNull();
  });

  it('should set session on login', () => {
    store.setSession('jwt-token-123', mockUser);

    expect(store.isAuthenticated()).toBe(true);
    expect(store.accessToken()).toBe('jwt-token-123');
    expect(store.user()).toEqual(mockUser);
  });

  it('should clear session on logout', () => {
    store.setSession('jwt-token-123', mockUser);
    store.clearSession();

    expect(store.isAuthenticated()).toBe(false);
    expect(store.accessToken()).toBeNull();
    expect(store.user()).toBeNull();
  });
});
