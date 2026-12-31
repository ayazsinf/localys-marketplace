/**
 * The operator's details shown on the legal pages (terms, privacy policy, legal notice).
 *
 * TODO before going live: replace every value in brackets with the real details.
 * French law (LCEN art. 6) requires the publisher's identity, the publication director
 * and the host's name, address and phone number to be shown.
 */
export const LEGAL_INFO = {
  company: '[Company name / Raison sociale]',
  legalForm: '[Legal form and share capital, e.g. SAS au capital de 1 000 EUR]',
  address: '[Registered office address]',
  registration: '[SIRET / RCS number]',
  vat: '[Intra-community VAT number]',
  director: '[Publication director name]',
  email: '[contact email]',
  host: '[Host name, address and phone number]',
  // Consumer mediator the operator has joined (Code de la consommation, L612-1): name and website.
  mediator: '[Consumer mediator name and website]',
  updated: '2026-12-31'
} as const;

export type LegalInfo = typeof LEGAL_INFO;
