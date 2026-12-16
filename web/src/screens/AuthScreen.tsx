// Login / registration — web port of ui/auth/AuthScreen.kt.
import { useState } from 'react';
import logo from '../assets/logo.webp';
import { isValidEmail, normalizeE164Phone, type AuthService } from '../data/auth';
import type { BackendMode } from '../data/backend';
import type { Category } from '../lib/types';
import { CategoryPicker } from '../ui/CategoryPicker';
import { GoogleLogo, Icon } from '../ui/Icon';

export interface PendingRegistration {
  fullName: string;
  email: string;
  whatsappPhone: string;
  category: Category;
}

interface Props {
  auth: AuthService;
  mode: BackendMode;
  onPendingRegistration: (p: PendingRegistration | null) => void;
}

type Method = 'google' | 'phone';

export function AuthScreen({ auth, mode, onPendingRegistration }: Props) {
  const isLocal = mode === 'local';
  const [registerMode, setRegisterMode] = useState(false);
  const [method, setMethod] = useState<Method>('google');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [status, setStatus] = useState<string | null>(null);

  // Phone login
  const [phoneInput, setPhoneInput] = useState('');
  const [codeSentTo, setCodeSentTo] = useState<string | null>(null);
  const [smsCode, setSmsCode] = useState('');

  // Registration / local login
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [regPhone, setRegPhone] = useState('');
  const [category, setCategory] = useState<Category>('Masculino');

  const reset = () => { setError(null); setStatus(null); };

  async function run(fn: () => Promise<void>) {
    reset();
    setLoading(true);
    try {
      await fn();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Falha na autenticação.');
    } finally {
      setLoading(false);
    }
  }

  async function sendCode(target?: string) {
    const e164 = target ?? normalizeE164Phone(phoneInput);
    if (!e164) {
      setError('Número inválido. Exemplo: 923 423 061 ou +244 923 423 061.');
      return;
    }
    await run(async () => {
      await auth.sendPhoneCode(e164, 'recaptcha-container');
      setCodeSentTo(e164);
      setStatus(`Código SMS enviado para ${e164}.`);
    });
  }

  async function submit() {
    if (registerMode) {
      const name = fullName.trim();
      const mail = email.trim();
      const phone = regPhone.trim();
      if (name.length < 2) return setError('Introduz o teu nome completo (mínimo 2 caracteres).');
      if (!isValidEmail(mail)) return setError('Introduz um endereço de e-mail válido.');
      if (phone.length < 6) return setError('Introduz um número de WhatsApp válido (mínimo 6 dígitos).');
      onPendingRegistration({ fullName: name, email: mail, whatsappPhone: phone, category });
      await run(async () => {
        try {
          if (isLocal) await auth.signInLocal!(name, mail);
          else await auth.signInWithGoogle();
        } catch (e) {
          onPendingRegistration(null);
          throw e;
        }
      });
      return;
    }
    if (isLocal) {
      const name = fullName.trim();
      if (name.length < 2) return setError('Introduz o teu nome (mínimo 2 caracteres).');
      onPendingRegistration(null);
      await run(() => auth.signInLocal!(name, email.trim() || null));
      return;
    }
    onPendingRegistration(null);
    if (method === 'google') {
      await run(() => auth.signInWithGoogle());
    } else if (!codeSentTo) {
      await sendCode();
    } else {
      const code = smsCode.trim();
      if (code.length < 6) return setError('Introduz o código de 6 dígitos recebido por SMS.');
      await run(() => auth.confirmPhoneCode(code));
    }
  }

  const buttonLabel = registerMode
    ? (isLocal ? 'Criar Conta Local' : 'Criar Conta com Google')
    : isLocal
      ? 'Entrar'
      : method === 'phone' && !codeSentTo
        ? 'Enviar Código SMS'
        : method === 'phone'
          ? 'Verificar e Entrar'
          : 'Entrar com Google';

  return (
    <div className="auth-screen">
      <div className="auth-card">
        <div className="auth-brand">
          <div className="auth-logo"><img src={logo} alt="Tá Cuiar Padel Team" /></div>
          <div className="brand-title">TÁ CUIAR</div>
          <div className="brand-sub">PADEL TEAM</div>
          <p className="muted center">{registerMode ? 'Criar Conta de Atleta' : 'Missa de Sábado 🎾'}</p>
        </div>

        {isLocal && (
          <div className="notice notice-teal">
            <Icon name="info" size={18} />
            <span><b>Modo Local</b> — os dados ficam guardados neste navegador. Configura o Firebase para sincronizar com a app Android.</span>
          </div>
        )}

        {!registerMode && !isLocal && (
          <div className="segmented" role="tablist">
            <button role="tab" aria-selected={method === 'google'} className={method === 'google' ? 'active' : ''}
              onClick={() => { setMethod('google'); reset(); }}>
              <Icon name="email" size={16} /> E-mail
            </button>
            <button role="tab" aria-selected={method === 'phone'} className={method === 'phone' ? 'active' : ''}
              onClick={() => { setMethod('phone'); reset(); }}>
              <Icon name="phone" size={16} /> Telemóvel
            </button>
          </div>
        )}

        <form className="stack" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
          {!registerMode && !isLocal && method === 'google' && (
            <div className="auth-info">
              <GoogleLogo size={28} />
              <div>
                <div className="strong">Iniciar sessão com o teu e-mail Google</div>
                <div className="muted small">Sincronização Cloud — inscrições de sábado, sorteios e perfil sincronizados.</div>
              </div>
            </div>
          )}

          {!registerMode && !isLocal && method === 'phone' && (
            <>
              <label className="field">
                <span>Número de telemóvel</span>
                <div className="input-icon">
                  <Icon name="phone" size={18} />
                  <input type="tel" inputMode="tel" autoComplete="tel" placeholder="923 423 061" value={phoneInput}
                    disabled={!!codeSentTo} onChange={(e) => setPhoneInput(e.target.value)} />
                </div>
              </label>
              {codeSentTo ? (
                <>
                  <label className="field">
                    <span>Código SMS</span>
                    <input className="code-input" inputMode="numeric" autoComplete="one-time-code" maxLength={6}
                      placeholder="••••••" value={smsCode} onChange={(e) => setSmsCode(e.target.value.replace(/\D/g, ''))} />
                  </label>
                  <div className="row between small">
                    <button type="button" className="link" onClick={() => { setCodeSentTo(null); setSmsCode(''); reset(); }}>Alterar número</button>
                    <button type="button" className="link" disabled={loading} onClick={() => void sendCode(codeSentTo)}>Reenviar código</button>
                  </div>
                </>
              ) : (
                <p className="muted small">Vais receber um código de verificação por SMS neste número para entrar.</p>
              )}
            </>
          )}

          {(registerMode || isLocal) && (
            <>
              <label className="field">
                <span>Nome completo</span>
                <div className="input-icon">
                  <Icon name="person" size={18} />
                  <input autoComplete="name" placeholder="Digite seu nome completo" value={fullName} onChange={(e) => setFullName(e.target.value)} />
                </div>
              </label>
              {(registerMode || isLocal) && (
                <label className="field">
                  <span>E-mail{!registerMode ? ' (opcional)' : ''}</span>
                  <div className="input-icon">
                    <Icon name="email" size={18} />
                    <input type="email" autoComplete="email" placeholder="Digite seu e-mail" value={email} onChange={(e) => setEmail(e.target.value)} />
                  </div>
                </label>
              )}
              {registerMode && (
                <>
                  <label className="field">
                    <span>WhatsApp</span>
                    <div className="input-icon">
                      <Icon name="phone" size={18} />
                      <input type="tel" inputMode="tel" placeholder="923423061" value={regPhone} onChange={(e) => setRegPhone(e.target.value)} />
                    </div>
                  </label>
                  <div className="field">
                    <span>Categoria</span>
                    <CategoryPicker value={category} onChange={setCategory} />
                  </div>
                </>
              )}
            </>
          )}

          {error && <div className="notice notice-error"><Icon name="warning" size={18} /><span>{error}</span></div>}
          {status && <div className="notice notice-teal"><Icon name="check" size={18} /><span>{status}</span></div>}

          <button type="submit" className="btn btn-lime btn-lg" disabled={loading}>
            {loading ? <span className="spinner" /> : !isLocal && !registerMode && method === 'google' ? <GoogleLogo /> : null}
            {loading ? 'A autenticar...' : buttonLabel}
          </button>
        </form>

        <div className="row center small gap-xs">
          <span className="muted">{registerMode ? 'Já tem conta?' : 'Ainda não tem conta?'}</span>
          <button className="link strong" onClick={() => { setRegisterMode(!registerMode); reset(); }}>
            {registerMode ? 'Entrar' : 'Criar conta'}
          </button>
        </div>
        <div id="recaptcha-container" />
      </div>
    </div>
  );
}
