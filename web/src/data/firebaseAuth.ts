import {
  GoogleAuthProvider, RecaptchaVerifier, browserLocalPersistence, getRedirectResult, onAuthStateChanged,
  setPersistence, signInWithPhoneNumber, signInWithPopup, signInWithRedirect, signOut,
  type Auth, type ConfirmationResult,
} from 'firebase/auth';
import type { AppUser, AuthService } from './auth';
import type { Unsubscribe } from './repository';

function friendlyAuthError(e: unknown): Error {
  const code = (e as { code?: string })?.code ?? '';
  const map: Record<string, string> = {
    'auth/popup-closed-by-user': 'Início de sessão cancelado.',
    'auth/cancelled-popup-request': 'Início de sessão cancelado.',
    'auth/operation-not-allowed':
      'Este método de login não está ativo no Firebase Console (Authentication → Sign-in method).',
    'auth/invalid-phone-number': 'Número de telemóvel inválido. Usa o formato +244 9XX XXX XXX.',
    'auth/invalid-verification-code': 'Código SMS inválido. Verifica e tenta novamente.',
    'auth/code-expired': 'O código SMS expirou. Pede um novo código.',
    'auth/too-many-requests': 'Demasiadas tentativas. Aguarda uns minutos e tenta novamente.',
    'auth/unauthorized-domain': 'Este domínio não está autorizado no Firebase (Authentication → Settings → Authorized domains).',
    'auth/network-request-failed': 'Sem ligação à internet.',
  };
  return new Error(map[code] ?? (e instanceof Error ? e.message : 'Falha na autenticação.'));
}

export class FirebaseAuthService implements AuthService {
  private confirmation: ConfirmationResult | null = null;
  private verifier: RecaptchaVerifier | null = null;

  constructor(private auth: Auth) {
    auth.languageCode = 'pt';
    setPersistence(auth, browserLocalPersistence).catch(() => undefined);
    getRedirectResult(auth).catch((e) => console.warn('Google redirect sign-in failed', e));
  }

  onAuthStateChanged(cb: (user: AppUser | null) => void): Unsubscribe {
    return onAuthStateChanged(this.auth, (u) =>
      cb(u ? { uid: u.uid, email: u.email, displayName: u.displayName, phoneNumber: u.phoneNumber } : null)
    );
  }

  async signInWithGoogle(): Promise<void> {
    const provider = new GoogleAuthProvider();
    provider.setCustomParameters({ prompt: 'select_account' });
    try {
      await signInWithPopup(this.auth, provider);
    } catch (e) {
      const code = (e as { code?: string })?.code;
      if (code === 'auth/popup-blocked' || code === 'auth/operation-not-supported-in-this-environment') {
        await signInWithRedirect(this.auth, provider);
        return;
      }
      throw friendlyAuthError(e);
    }
  }

  async sendPhoneCode(phoneE164: string, recaptchaContainer: string): Promise<void> {
    try {
      this.verifier?.clear();
      this.verifier = new RecaptchaVerifier(this.auth, recaptchaContainer, { size: 'invisible' });
      this.confirmation = await signInWithPhoneNumber(this.auth, phoneE164, this.verifier);
    } catch (e) {
      this.verifier?.clear();
      this.verifier = null;
      throw friendlyAuthError(e);
    }
  }

  async confirmPhoneCode(code: string): Promise<void> {
    if (!this.confirmation) throw new Error('Pede primeiro o código SMS.');
    try {
      await this.confirmation.confirm(code);
      this.confirmation = null;
    } catch (e) {
      throw friendlyAuthError(e);
    }
  }

  async signOut(): Promise<void> {
    await signOut(this.auth);
  }
}
