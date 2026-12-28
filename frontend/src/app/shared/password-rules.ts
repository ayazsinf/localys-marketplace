/** The rules the backend enforces on new passwords (sign-up and reset). Labels are translation keys. */
export function passwordRules(password: string): { label: string; valid: boolean }[] {
  return [
    { label: 'AUTH.RULE_LENGTH', valid: password.length >= 8 },
    { label: 'AUTH.RULE_UPPER', valid: /[A-Z]/.test(password) },
    { label: 'AUTH.RULE_LOWER', valid: /[a-z]/.test(password) },
    { label: 'AUTH.RULE_DIGIT', valid: /\d/.test(password) },
    { label: 'AUTH.RULE_SPECIAL', valid: /[^A-Za-z0-9]/.test(password) }
  ];
}
