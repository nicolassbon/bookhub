import { routes } from './app.routes';

describe('routes', () => {
  it.each(['forgot-password', 'reset-password'])('should serve /%s instead of the fallback', path => {
    expect(routes.some(route => route.path === path)).toBe(true);
  });
});
