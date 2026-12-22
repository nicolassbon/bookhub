/**
 * EPUB files can carry scripts, and the frames that show them share the origin of the app.
 * The policy in index.html is the only thing that stops those scripts.
 */
describe('Content Security Policy', () => {
  it('blocks inline, blob and third-party scripts', async () => {
    const fileSystem = 'node:fs';
    const { readFileSync } = await import(/* @vite-ignore */ fileSystem);
    const page = new DOMParser().parseFromString(readFileSync('src/index.html', 'utf8'), 'text/html');

    const policy = page.querySelector('meta[http-equiv="Content-Security-Policy"]')?.getAttribute('content') ?? '';
    const directives = new Map(
      policy.split(';').map(directive => {
        const [name, ...sources] = directive.trim().split(/\s+/);
        return [name, sources] as const;
      })
    );

    expect(directives.get('script-src')).toEqual(["'self'", "'wasm-unsafe-eval'"]);
    expect(directives.get('object-src')).toEqual(["'none'"]);
    expect(directives.get('base-uri')).toEqual(["'self'"]);
  });
});
