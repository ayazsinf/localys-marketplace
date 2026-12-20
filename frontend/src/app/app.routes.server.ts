import { RenderMode, ServerRoute } from '@angular/ssr';

/**
 * Public pages are rendered on the server so search engines and link previews (WhatsApp,
 * Facebook, ...) see their content and meta tags. Signed-in pages stay client-rendered: the
 * server renders anonymously and they hold nothing worth indexing.
 */
export const serverRoutes: ServerRoute[] = [
  { path: '', renderMode: RenderMode.Server },
  { path: 'about', renderMode: RenderMode.Server },
  { path: 'contact', renderMode: RenderMode.Server },
  { path: 'categories', renderMode: RenderMode.Server },
  { path: 'legal/:page', renderMode: RenderMode.Server },
  { path: 'products/:id', renderMode: RenderMode.Server },
  { path: 'products/:id/:slug', renderMode: RenderMode.Server },
  { path: 'users/:id', renderMode: RenderMode.Server },
  { path: '**', renderMode: RenderMode.Client }
];
