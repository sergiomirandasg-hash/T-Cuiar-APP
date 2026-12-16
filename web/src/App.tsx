import { useEffect, useRef, useState } from 'react';
import type { AppUser } from './data/auth';
import { loadBackend, type Backend } from './data/backend';
import { AuthScreen, type PendingRegistration } from './screens/AuthScreen';
import { MainScreen } from './screens/MainScreen';
import { PadelProvider, usePadel } from './state/PadelStore';
import { useToast } from './ui/Toast';
import logo from './assets/logo.webp';

const PENDING_KEY = 'tcuiar:pendingRegistration';

export function App() {
  const [backend, setBackend] = useState<Backend | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [user, setUser] = useState<AppUser | null | undefined>(undefined);
  // Kept in sessionStorage so it survives the Google sign-in redirect fallback.
  const [pending, setPendingState] = useState<PendingRegistration | null>(() => {
    try {
      return JSON.parse(sessionStorage.getItem(PENDING_KEY) ?? 'null');
    } catch {
      return null;
    }
  });
  const setPending = (p: PendingRegistration | null) => {
    if (p) sessionStorage.setItem(PENDING_KEY, JSON.stringify(p));
    else sessionStorage.removeItem(PENDING_KEY);
    setPendingState(p);
  };

  useEffect(() => {
    loadBackend().then(setBackend).catch((e) => {
      console.error(e);
      setLoadError(e instanceof Error ? e.message : String(e));
    });
  }, []);

  useEffect(() => (backend ? backend.auth.onAuthStateChanged(setUser) : undefined), [backend]);

  if (loadError) {
    return <Splash text={`Erro ao iniciar a app: ${loadError}`} />;
  }
  if (!backend || user === undefined) return <Splash text="A verificar sessão..." />;

  if (!user) {
    return <AuthScreen auth={backend.auth} mode={backend.mode} onPendingRegistration={setPending} />;
  }

  return (
    <PadelProvider key={user.uid} backend={backend} user={user}>
      <PendingRegistrationSaver pending={pending} onDone={() => setPending(null)} />
      <MainScreen onSignOut={() => { setPending(null); void backend.auth.signOut(); }} />
    </PadelProvider>
  );
}

/** Saves the athlete profile collected on the "Criar conta" form once signed in. */
function PendingRegistrationSaver({ pending, onDone }: { pending: PendingRegistration | null; onDone: () => void }) {
  const store = usePadel();
  const toast = useToast();
  const handled = useRef<PendingRegistration | null>(null);

  useEffect(() => {
    if (!pending || handled.current === pending) return;
    handled.current = pending;
    store
      .saveAthleteProfile({ ...pending })
      .then(() => toast(`Conta criada e perfil guardado para ${pending.fullName}!`, 'success'))
      .catch((e) => toast(e instanceof Error ? e.message : 'Erro ao guardar perfil.', 'error'))
      .finally(onDone);
  }, [pending, store, toast, onDone]);

  return null;
}

function Splash({ text }: { text: string }) {
  return (
    <div className="splash">
      <img src={logo} alt="" width={96} height={96} />
      <div className="brand-title">TÁ CUIAR</div>
      <div className="muted">{text}</div>
    </div>
  );
}
