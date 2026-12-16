// Chooses the backend at startup. With Firebase env vars set, the web app
// uses Firebase Auth + Firestore + Firebase AI Logic (shared with the Android
// app). Without them it runs fully in the browser ("Modo Local").
// Firebase is loaded with dynamic imports so Local mode never downloads it.

import type { BotEngine } from '../ai/botTypes';
import { LocalAuthService, type AuthService } from './auth';
import type { PadelRepository } from './repository';

export type BackendMode = 'firebase' | 'local';

export interface Backend {
  mode: BackendMode;
  auth: AuthService;
  repo: PadelRepository;
  bot: BotEngine;
}

const env = import.meta.env;

export function isFirebaseConfigured(): boolean {
  return !!(env.VITE_FIREBASE_API_KEY && env.VITE_FIREBASE_PROJECT_ID && env.VITE_FIREBASE_APP_ID);
}

async function loadFirebaseBackend(): Promise<Backend> {
  const [{ initializeApp }, { getAuth }, { getFirestore }, { FirebaseAuthService }, { FirestorePadelRepository }, { GeminiBotEngine }] =
    await Promise.all([
      import('firebase/app'),
      import('firebase/auth'),
      import('firebase/firestore'),
      import('./firebaseAuth'),
      import('./firestoreRepository'),
      import('../ai/geminiBot'),
    ]);

  const app = initializeApp({
    apiKey: env.VITE_FIREBASE_API_KEY,
    authDomain: env.VITE_FIREBASE_AUTH_DOMAIN || `${env.VITE_FIREBASE_PROJECT_ID}.firebaseapp.com`,
    projectId: env.VITE_FIREBASE_PROJECT_ID,
    storageBucket: env.VITE_FIREBASE_STORAGE_BUCKET,
    messagingSenderId: env.VITE_FIREBASE_MESSAGING_SENDER_ID,
    appId: env.VITE_FIREBASE_APP_ID,
  });

  // App Check (web equivalent of AppCheckInit.kt) — optional.
  if (env.VITE_RECAPTCHA_ENTERPRISE_SITE_KEY) {
    try {
      const { initializeAppCheck, ReCaptchaEnterpriseProvider } = await import('firebase/app-check');
      initializeAppCheck(app, {
        provider: new ReCaptchaEnterpriseProvider(env.VITE_RECAPTCHA_ENTERPRISE_SITE_KEY),
        isTokenAutoRefreshEnabled: true,
      });
    } catch (e) {
      console.error('Failed to initialize Firebase App Check', e);
    }
  }

  const auth = getAuth(app);
  const dbId = env.VITE_FIRESTORE_DATABASE_ID?.trim();
  const db = dbId ? getFirestore(app, dbId) : getFirestore(app);
  return {
    mode: 'firebase',
    auth: new FirebaseAuthService(auth),
    repo: new FirestorePadelRepository(db, auth),
    bot: new GeminiBotEngine(
      app,
      env.VITE_GEMINI_PRIMARY_MODEL || 'gemini-4-hydrogen',
      env.VITE_GEMINI_FALLBACK_MODEL || 'gemini-3.5-flash-lite'
    ),
  };
}

async function loadLocalBackend(): Promise<Backend> {
  const [{ LocalPadelRepository }, { LocalBotEngine }] = await Promise.all([
    import('./localRepository'),
    import('../ai/localBot'),
  ]);
  return { mode: 'local', auth: new LocalAuthService(), repo: new LocalPadelRepository(), bot: new LocalBotEngine() };
}

export function loadBackend(): Promise<Backend> {
  return isFirebaseConfigured() ? loadFirebaseBackend() : loadLocalBackend();
}
