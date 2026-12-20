import {
  AngularNodeAppEngine,
  createNodeRequestHandler,
  isMainModule,
  writeResponseToNodeResponse
} from '@angular/ssr/node';
import express from 'express';
import { join } from 'node:path';

const browserDistFolder = join(import.meta.dirname, '../browser');
const apiOrigin = (process.env['API_INTERNAL_URL'] || 'http://localhost:8080').replace(/\/$/, '');
const siteUrl = (process.env['SITE_URL'] || 'https://localys.shop').replace(/\/$/, '');

const app = express();
// Behind nginx: trust X-Forwarded-* for the protocol and host of the original request.
app.set('trust proxy', true);
app.disable('x-powered-by');

const angularApp = new AngularNodeAppEngine();

/** Private and transactional pages hold nothing worth indexing. */
const ROBOTS_TXT = `User-agent: *
Disallow: /profile
Disallow: /listings
Disallow: /favorites
Disallow: /saved-searches
Disallow: /messages
Disallow: /notifications
Disallow: /cart
Disallow: /checkout
Disallow: /orders
Disallow: /offers
Disallow: /wallet
Disallow: /admin
Disallow: /account-status
Allow: /

Sitemap: ${siteUrl}/sitemap.xml
`;

app.get('/robots.txt', (_req, res) => {
  res.type('text/plain').set('Cache-Control', 'public, max-age=3600').send(ROBOTS_TXT);
});

/** The sitemap is built by the backend from the live listings. */
app.get('/sitemap.xml', async (_req, res) => {
  try {
    const upstream = await fetch(`${apiOrigin}/api/seo/sitemap.xml`, { signal: AbortSignal.timeout(10000) });
    if (!upstream.ok) {
      res.sendStatus(502);
      return;
    }
    res.type('application/xml').set('Cache-Control', 'public, max-age=3600').send(await upstream.text());
  } catch {
    res.sendStatus(502);
  }
});

/**
 * Local runs without nginx (PROXY_API=true): forward /api, /auth and /uploads to the backend.
 * In production nginx sends those paths to the backend directly and this stays off.
 */
if (process.env['PROXY_API'] === 'true') {
  app.use(['/api', '/auth', '/uploads'], express.raw({ type: '*/*', limit: '25mb' }), async (req, res) => {
    try {
      const headers = new Headers();
      for (const [key, value] of Object.entries(req.headers)) {
        if (typeof value === 'string' && !['host', 'connection', 'content-length'].includes(key)) {
          headers.set(key, value);
        }
      }
      const hasBody = !['GET', 'HEAD'].includes(req.method) && Buffer.isBuffer(req.body) && req.body.length > 0;
      const upstream = await fetch(`${apiOrigin}${req.originalUrl}`, {
        method: req.method,
        headers,
        body: hasBody ? req.body : undefined,
        redirect: 'manual'
      });
      res.status(upstream.status);
      upstream.headers.forEach((value, key) => {
        if (!['content-encoding', 'content-length', 'transfer-encoding', 'set-cookie'].includes(key)) {
          res.setHeader(key, value);
        }
      });
      const cookies = upstream.headers.getSetCookie();
      if (cookies.length) {
        res.setHeader('set-cookie', cookies);
      }
      res.send(Buffer.from(await upstream.arrayBuffer()));
    } catch {
      res.sendStatus(502);
    }
  });
}

/**
 * Backend paths never reach Angular: rendering the app for them would make it request itself.
 * (In production nginx routes them to the backend before they get here.)
 */
app.use(['/api', '/auth', '/uploads', '/ws'], (_req, res) => {
  res.sendStatus(404);
});

app.get('/healthz', (_req, res) => {
  res.type('text/plain').send('ok');
});

/** Built files and assets. Only content-hashed names (main-AB12CD34.js) may be cached for long. */
const HASHED_FILE = /[.-][A-Z0-9]{8,}\.(js|mjs|css)$/;
app.use(
  express.static(browserDistFolder, {
    index: false,
    redirect: false,
    setHeaders: (res, path) => {
      res.setHeader('Cache-Control', HASHED_FILE.test(path) ? 'public, max-age=31536000, immutable' : 'no-cache');
    }
  })
);

/** Everything else goes to Angular: server-rendered for public pages, the client shell for the rest. */
app.use((req, res, next) => {
  angularApp
    .handle(req)
    .then(response => (response ? writeResponseToNodeResponse(response, res) : next()))
    .catch(next);
});

if (isMainModule(import.meta.url) || process.env['pm_id']) {
  const port = Number(process.env['PORT'] || 4000);
  app.listen(port, (error?: Error) => {
    if (error) {
      throw error;
    }
    console.log(`Localys frontend listening on http://localhost:${port}`);
  });
}

/** Used by the Angular CLI dev server and build. */
export const reqHandler = createNodeRequestHandler(app);
