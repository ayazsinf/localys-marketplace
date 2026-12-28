import { HttpInterceptorFn } from '@angular/common/http';
import { InjectionToken, REQUEST, inject } from '@angular/core';

/**
 * Where the server-side renderer reaches the backend (e.g. http://backend:8080), so it calls it
 * directly inside the network instead of going out through the public domain. Only provided
 * on the server; in the browser requests keep their relative /api paths.
 */
export const SERVER_API_ORIGIN = new InjectionToken<string | null>('SERVER_API_ORIGIN');

const BACKEND_PATH = /^\/(api|auth)(\/|$)/;

/**
 * Server only, registered as a root interceptor (after the HTTP transfer cache). By then Angular
 * has already made relative URLs absolute against the page being rendered (https://localys.shop/api/...),
 * so both forms are recognised and pointed at the backend.
 */
export const serverApiInterceptor: HttpInterceptorFn = (req, next) => {
  const origin = inject(SERVER_API_ORIGIN, { optional: true });
  if (!origin) {
    return next(req);
  }
  const pageOrigin = originOf(inject(REQUEST, { optional: true })?.url);
  let path: string | null = null;
  if (req.url.startsWith('/')) {
    path = req.url;
  } else {
    try {
      const url = new URL(req.url);
      if (url.origin === pageOrigin) {
        path = url.pathname + url.search;
      }
    } catch {
      path = null;
    }
  }
  if (path && BACKEND_PATH.test(path)) {
    return next(req.clone({ url: `${origin.replace(/\/$/, '')}${path}` }));
  }
  return next(req);
};

function originOf(url: string | undefined): string | null {
  try {
    return url ? new URL(url).origin : null;
  } catch {
    return null;
  }
}
