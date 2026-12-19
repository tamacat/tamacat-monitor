import { t } from '../../lib/boot';
import type { User } from '../../lib/types';

export const LOCALES: Record<string, string> = { en: 'English', ja: '日本語' };

export const isLocked = (u: User): boolean => u.lockedUntil !== null && Date.parse(u.lockedUntil) > Date.now();

export function statusText(u: User): string {
  if (!u.enabled) return t('status.disabled');
  if (isLocked(u)) return t('status.locked');
  return t(u.mustChangePassword ? 'status.mustChangePassword' : 'status.enabled');
}

export const hasSecondFactor = (u: User): boolean => u.mfaEnabled || u.passkeyCount > 0;

/** TOTP and passkeys: what the user can use after the password (or, for passkeys, instead of it). */
export function secondFactorText(u: User): string {
  const parts = [u.mfaEnabled && t('mfa.totp'), u.passkeyCount > 0 && t('passkey.count', { n: u.passkeyCount })].filter(Boolean);
  return parts.join(' / ') || '-';
}
