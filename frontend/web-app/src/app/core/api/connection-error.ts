import { HttpErrorResponse } from '@angular/common/http';

/** The browser reports 0; the service worker, the proxy and the gateway answer with the others. */
const UNREACHABLE = [0, 502, 503, 504];

/** Tells a server that could not be reached from one that answered and refused. */
export function isConnectionError(error: unknown): boolean {
  return error instanceof HttpErrorResponse && UNREACHABLE.includes(error.status);
}
