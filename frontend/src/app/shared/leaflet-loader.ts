import type * as Leaflet from 'leaflet';

/**
 * Loads Leaflet on demand (browser only: it touches window as soon as it is imported).
 * Leaflet is a CommonJS package, so a dynamic import puts its API under `default`.
 */
export async function loadLeaflet(): Promise<typeof Leaflet> {
  const module = await import('leaflet');
  return ((module as unknown as { default?: typeof Leaflet }).default ?? module) as typeof Leaflet;
}
