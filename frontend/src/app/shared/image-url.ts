import { environment } from '../../environments/environment';

/** Turns a stored image path into a URL the browser can load from the API host. */
export function resolveImageUrl(url?: string | null): string {
  if (!url) {
    return '';
  }
  const origin = globalThis.location?.origin ?? '';
  if (origin && url.startsWith(origin) && environment.apiUrl.startsWith('http')) {
    return `${environment.apiUrl}${url.substring(origin.length)}`;
  }
  if (url.startsWith('http://') || url.startsWith('https://')) {
    return url;
  }
  const normalized = url.startsWith('/') ? url : `/${url}`;
  return `${environment.apiUrl}${normalized}`;
}
