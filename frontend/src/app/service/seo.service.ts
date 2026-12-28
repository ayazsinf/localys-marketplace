import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { environment } from '../../environments/environment';
import { SUPPORTED_LANGS } from './language.service';

export interface SeoPage {
  /** Already translated; " | Localys" is added. Leave out for the plain site title. */
  title?: string;
  description?: string;
  /** Absolute, or a path on this site. */
  image?: string | null;
  type?: 'website' | 'product' | 'profile';
  /** Canonical path; defaults to the current URL without its query string. */
  path?: string;
  /** Keep the page out of search results (private and transactional pages). */
  noindex?: boolean;
  /** Structured data (schema.org) for rich results. */
  jsonLd?: Record<string, unknown> | null;
}

const SITE_NAME = 'Localys';
const OG_LOCALES: Record<string, string> = { en: 'en_GB', fr: 'fr_FR', tr: 'tr_TR' };
const JSON_LD_ID = 'seo-json-ld';

/** Title, description, Open Graph / Twitter cards, canonical and hreflang links, JSON-LD. */
@Injectable({ providedIn: 'root' })
export class SeoService {
  private readonly title = inject(Title);
  private readonly meta = inject(Meta);
  private readonly document = inject(DOCUMENT);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  readonly siteUrl = environment.siteUrl.replace(/\/$/, '');

  setPage(page: SeoPage): void {
    const fullTitle = page.title ? `${page.title} | ${SITE_NAME}` : this.translate.instant('SEO.HOME_TITLE');
    const description = truncate(page.description || this.translate.instant('SEO.DEFAULT_DESCRIPTION'), 160);
    const canonical = this.absolute(page.path ?? this.currentPath());
    const image = this.absolute(page.image || '/assets/og-default.png');
    const lang = this.translate.currentLang || 'en';

    this.title.setTitle(fullTitle);
    this.setName('description', description);
    this.setName('robots', page.noindex ? 'noindex, nofollow' : 'index, follow');

    this.setProperty('og:site_name', SITE_NAME);
    this.setProperty('og:title', fullTitle);
    this.setProperty('og:description', description);
    this.setProperty('og:type', page.type === 'product' ? 'product' : page.type ?? 'website');
    this.setProperty('og:url', canonical);
    this.setProperty('og:image', image);
    this.setProperty('og:locale', OG_LOCALES[lang] ?? 'en_GB');

    this.setName('twitter:card', 'summary_large_image');
    this.setName('twitter:title', fullTitle);
    this.setName('twitter:description', description);
    this.setName('twitter:image', image);

    this.setLinks(canonical, !page.noindex);
    this.setJsonLd(page.jsonLd ?? null);
  }

  absolute(pathOrUrl: string): string {
    if (/^https?:\/\//i.test(pathOrUrl)) {
      return pathOrUrl;
    }
    return `${this.siteUrl}${pathOrUrl.startsWith('/') ? '' : '/'}${pathOrUrl}`;
  }

  private currentPath(): string {
    const path = this.router.url.split(/[?#]/)[0];
    return path || '/';
  }

  private setName(name: string, content: string): void {
    this.meta.updateTag({ name, content }, `name="${name}"`);
  }

  private setProperty(property: string, content: string): void {
    this.meta.updateTag({ property, content }, `property="${property}"`);
  }

  private setLinks(canonical: string, withAlternates: boolean): void {
    const head = this.document.head;
    head.querySelectorAll('link[rel="canonical"], link[rel="alternate"][hreflang]').forEach(link => link.remove());

    head.appendChild(this.link({ rel: 'canonical', href: canonical }));
    if (!withAlternates) {
      return;
    }
    for (const lang of SUPPORTED_LANGS) {
      head.appendChild(this.link({ rel: 'alternate', hreflang: lang, href: `${canonical}?lang=${lang}` }));
    }
    head.appendChild(this.link({ rel: 'alternate', hreflang: 'x-default', href: canonical }));
  }

  private link(attributes: Record<string, string>): HTMLLinkElement {
    const link = this.document.createElement('link');
    for (const [key, value] of Object.entries(attributes)) {
      link.setAttribute(key, value);
    }
    return link;
  }

  private setJsonLd(data: Record<string, unknown> | null): void {
    this.document.getElementById(JSON_LD_ID)?.remove();
    if (!data) {
      return;
    }
    const script = this.document.createElement('script');
    script.id = JSON_LD_ID;
    script.type = 'application/ld+json';
    // "<" is escaped so text in a listing cannot close the script element.
    script.textContent = JSON.stringify(data).replace(/</g, '\\u003c');
    this.document.head.appendChild(script);
  }
}

function truncate(text: string, max: number): string {
  const clean = text.replace(/\s+/g, ' ').trim();
  return clean.length <= max ? clean : `${clean.slice(0, max - 1).trimEnd()}…`;
}

/** "Vélo de course 54 cm!" -> "velo-de-course-54-cm" (also used for listing URLs). */
export function slugify(text: string | null | undefined): string {
  return (text ?? '')
    .toLocaleLowerCase('tr')
    .replace(/ı/g, 'i')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/ß/g, 'ss')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 80)
    .replace(/-+$/, '');
}
