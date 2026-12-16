// Authentication contract (ported from ui/auth/AuthScreen.kt).
// Firebase mode: Google sign-in (popup, redirect fallback) and SMS phone
// sign-in. Local mode: a device-only athlete session.

import type { Unsubscribe } from './repository';

export interface AppUser {
  uid: string;
  email: string | null;
  displayName: string | null;
  phoneNumber: string | null;
}

export interface AuthService {
  onAuthStateChanged(cb: (user: AppUser | null) => void): Unsubscribe;
  signInWithGoogle(): Promise<void>;
  /** Sends the SMS code; `recaptchaContainer` is an element id for the invisible reCAPTCHA. */
  sendPhoneCode(phoneE164: string, recaptchaContainer: string): Promise<void>;
  confirmPhoneCode(code: string): Promise<void>;
  /** Local mode only: starts a device-only session. */
  signInLocal?(displayName: string, email: string | null): Promise<void>;
  signOut(): Promise<void>;
}

/** Same rules as normalizeE164Phone in AuthScreen.kt (Angola +244 default). */
export function normalizeE164Phone(raw: string): string | null {
  const cleaned = raw.trim().replace(/[\s\-().]/g, '');
  if (!cleaned) return null;
  let withPlus: string;
  if (cleaned.startsWith('+')) withPlus = cleaned;
  else if (cleaned.startsWith('00') && cleaned.length > 4) withPlus = `+${cleaned.slice(2)}`;
  else if (cleaned.length === 9 && /^\d+$/.test(cleaned)) withPlus = `+244${cleaned}`;
  else if (/^\d+$/.test(cleaned) && cleaned.length >= 10) withPlus = `+${cleaned}`;
  else return null;
  const digits = withPlus.slice(1);
  return digits.length >= 8 && digits.length <= 15 && /^\d+$/.test(digits) ? withPlus : null;
}

export function isValidEmail(email: string): boolean {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
}

const LOCAL_USER_KEY = 'tcuiar:localUser';

export class LocalAuthService implements AuthService {
  private listeners = new Set<(u: AppUser | null) => void>();

  private current(): AppUser | null {
    try {
      const raw = localStorage.getItem(LOCAL_USER_KEY);
      return raw ? (JSON.parse(raw) as AppUser) : null;
    } catch {
      return null;
    }
  }

  private emit() {
    const u = this.current();
    this.listeners.forEach((cb) => cb(u));
  }

  onAuthStateChanged(cb: (user: AppUser | null) => void): Unsubscribe {
    this.listeners.add(cb);
    queueMicrotask(() => cb(this.current()));
    return () => this.listeners.delete(cb);
  }

  async signInLocal(displayName: string, email: string | null): Promise<void> {
    // One athlete per browser: keep a stable uid so local data survives sign-out.
    const existing = localStorage.getItem('tcuiar:localUid');
    const uid = existing ?? `local-${crypto.randomUUID().replace(/-/g, '').slice(0, 20)}`;
    localStorage.setItem('tcuiar:localUid', uid);
    const name = displayName.trim() || 'Atleta';
    localStorage.setItem(LOCAL_USER_KEY, JSON.stringify({ uid, email, displayName: name, phoneNumber: null }));
    this.emit();
  }

  async signInWithGoogle(): Promise<void> {
    throw new Error('Login Google indisponível no Modo Local. Configura o Firebase (ver README).');
  }

  async sendPhoneCode(): Promise<void> {
    throw new Error('Login por SMS indisponível no Modo Local. Configura o Firebase (ver README).');
  }

  async confirmPhoneCode(): Promise<void> {
    throw new Error('Login por SMS indisponível no Modo Local.');
  }

  async signOut(): Promise<void> {
    localStorage.removeItem(LOCAL_USER_KEY);
    this.emit();
  }
}
