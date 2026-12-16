// App shell — port of PadelTeamScreen.kt. Bottom navigation on phones,
// side rail on tablets/desktop. Tabs live in the URL hash so the browser /
// Android back button works like the original BackHandler.

import { useEffect, useState } from 'react';
import logo from '../assets/logo.webp';
import type { Player } from '../lib/types';
import { usePadel } from '../state/PadelStore';
import { Dialog } from '../ui/Dialog';
import { Icon, type IconName } from '../ui/Icon';
import { useToast } from '../ui/Toast';
import { BotTab } from './BotTab';
import { ClubTab, type ClubSubTab } from './ClubTab';
import { DashboardTab } from './DashboardTab';
import { DuplasTab } from './DuplasTab';
import { InscriptionsTab } from './InscriptionsTab';

export type Tab = 'missa' | 'inscricoes' | 'duplas' | 'bot' | 'clube';

const TABS: { id: Tab; label: string; icon: IconName; adminOnly?: boolean }[] = [
  { id: 'missa', label: 'Missa', icon: 'home' },
  { id: 'inscricoes', label: 'Inscrições', icon: 'list' },
  { id: 'duplas', label: 'Duplas', icon: 'groups' },
  { id: 'bot', label: 'Bot WA', icon: 'chat', adminOnly: true },
  { id: 'clube', label: 'Clube', icon: 'person', adminOnly: true },
];

const CLUB_SUBS: ClubSubTab[] = ['registo', 'fama', 'regras', 'pagar'];

function parseHash(): { tab: Tab; sub: ClubSubTab } {
  const [tab, sub] = window.location.hash.replace(/^#\/?/, '').split('/');
  return {
    tab: (TABS.some((t) => t.id === tab) ? tab : 'missa') as Tab,
    sub: (CLUB_SUBS.includes(sub as ClubSubTab) ? sub : 'registo') as ClubSubTab,
  };
}

function useHashRoute() {
  const [route, setRoute] = useState(parseHash);
  useEffect(() => {
    const onHash = () => setRoute(parseHash());
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);
  const navigate = (tab: Tab, sub?: ClubSubTab) => {
    const hash = tab === 'clube' ? `#/clube/${sub ?? route.sub}` : `#/${tab}`;
    if (window.location.hash !== hash) window.location.hash = hash;
  };
  return { ...route, navigate };
}

export function MainScreen({ onSignOut }: { onSignOut: () => void }) {
  const store = usePadel();
  const toast = useToast();
  const { tab, sub, navigate } = useHashRoute();
  const { isAdminMode, profile, user, backend } = store;

  const [playerToDelete, setPlayerToDelete] = useState<Player | null>(null);
  const [showAdminMenu, setShowAdminMenu] = useState(false);
  const [showRoleDialog, setShowRoleDialog] = useState(false);
  const [dismissedError, setDismissedError] = useState<string | null>(null);

  const firestoreError =
    (store.playersState.status === 'error' && store.playersState.message) ||
    (store.winnersState.status === 'error' && store.winnersState.message) ||
    (store.profileState.status === 'error' && store.profileState.message) ||
    null;

  const visibleTabs = TABS.filter((t) => isAdminMode || !t.adminOnly);
  const activeTab: Tab = !isAdminMode && (tab === 'bot' || tab === 'clube') ? 'missa' : tab;

  useEffect(() => {
    if (!isAdminMode) {
      if (tab === 'bot' || tab === 'clube') navigate('missa');
      setShowAdminMenu(false);
      setPlayerToDelete(null);
    }
  }, [isAdminMode]);

  const athleteName = profile?.fullName ?? user.displayName ?? user.phoneNumber;
  const goProfile = () => isAdminMode && navigate('clube', 'registo');

  return (
    <div className="app-shell">
      <nav className="nav-rail" aria-label="Navegação principal">
        <div className="rail-brand">
          <img src={logo} alt="" />
          <div>
            <div className="brand-title sm">TÁ CUIAR</div>
            <div className="brand-sub sm">PADEL TEAM</div>
          </div>
        </div>
        {visibleTabs.map((t) => (
          <button key={t.id} className={`rail-item${activeTab === t.id ? ' active' : ''}`} onClick={() => navigate(t.id)}
            aria-current={activeTab === t.id ? 'page' : undefined}>
            <Icon name={t.icon} size={22} />
            <span>{t.label}</span>
          </button>
        ))}
        <div className="rail-footer">
          {backend.mode === 'local' && <span className="badge badge-teal">Modo Local</span>}
          <button className="rail-item" onClick={onSignOut}><Icon name="logout" size={20} /><span>Sair</span></button>
        </div>
      </nav>

      <div className="main-column">
        <header className="app-header">
          <div className="header-brand">
            <img src={logo} alt="Tá Cuiar Padel Team Logo" className="header-logo" />
            <div className="min0">
              <div className="brand-title sm">TÁ CUIAR <span className="brand-sub sm inline">PADEL TEAM</span></div>
              {athleteName ? <div className="header-sub ellipsis">Missa de Sábado 🎾 • {athleteName}</div> : null}
            </div>
          </div>
          <div className="header-actions">
            <button className={`role-pill${isAdminMode ? ' admin' : ''}`} onClick={() => setShowRoleDialog(true)} title="Alternar modo de acesso">
              <Icon name={isAdminMode ? 'shield' : 'person'} size={14} />
              {isAdminMode ? 'ADMIN' : 'UTILIZADOR'}
            </button>
            {isAdminMode ? (
              <>
                <button className="icon-btn" onClick={goProfile} title="Perfil de Atleta" aria-label="Perfil de Atleta"><Icon name="person" /></button>
                <button className="icon-btn" onClick={() => setShowAdminMenu(true)} title="Definições Admin" aria-label="Definições Admin"><Icon name="settings" /></button>
              </>
            ) : (
              <button className="icon-btn" onClick={onSignOut} title="Terminar Sessão" aria-label="Terminar Sessão"><Icon name="logout" /></button>
            )}
          </div>
        </header>

        {firestoreError && firestoreError !== dismissedError && (
          <div className="sync-error">
            <Icon name="warning" size={18} />
            <span>{firestoreError}</span>
            <button className="icon-btn sm" aria-label="Fechar aviso" onClick={() => setDismissedError(firestoreError)}><Icon name="close" size={18} /></button>
          </div>
        )}

        <main className="content" key={activeTab}>
          {activeTab === 'missa' && (
            <DashboardTab
              onGoToRegister={() => navigate('inscricoes')}
              onGoToDuplas={() => navigate('duplas')}
              onGoToProfile={goProfile}
              onGoToBot={() => isAdminMode && navigate('bot')}
              onGoToRules={() => isAdminMode && navigate('clube', 'regras')}
            />
          )}
          {activeTab === 'inscricoes' && <InscriptionsTab onRemove={(p) => isAdminMode && setPlayerToDelete(p)} />}
          {activeTab === 'duplas' && <DuplasTab />}
          {activeTab === 'bot' && isAdminMode && <BotTab />}
          {activeTab === 'clube' && isAdminMode && <ClubTab sub={sub} onSubChange={(s) => navigate('clube', s)} onSignOut={onSignOut} />}
        </main>
      </div>

      <nav className="bottom-nav" aria-label="Navegação principal">
        {visibleTabs.map((t) => (
          <button key={t.id} className={`bottom-item${activeTab === t.id ? ' active' : ''}`} onClick={() => navigate(t.id)}
            aria-current={activeTab === t.id ? 'page' : undefined}>
            <span className="bottom-icon"><Icon name={t.icon} size={22} /></span>
            <span>{t.label}</span>
          </button>
        ))}
      </nav>

      {/* Cancel inscription */}
      <Dialog
        open={isAdminMode && playerToDelete !== null}
        onClose={() => setPlayerToDelete(null)}
        title={<><Icon name="warning" className="gold" /> Cancelar Inscrição?</>}
        actions={
          <>
            <button className="btn btn-ghost" onClick={() => setPlayerToDelete(null)}>Manter Inscrito</button>
            <button className="btn btn-coral" onClick={() => {
              const p = playerToDelete!;
              setPlayerToDelete(null);
              store.removePlayer(p)
                .then(() => toast(`${p.name} removido da lista.`))
                .catch((e) => toast(e instanceof Error ? e.message : 'Erro ao remover.', 'error'));
            }}>Confirmar Remoção</button>
          </>
        }
      >
        <p>Tens a certeza que desejas cancelar a inscrição de <b>{playerToDelete?.name}</b>?</p>
        <div className="fine-box">
          <div className="coral strong">⚠️ LEMBRETE DE MULTA:</div>
          <div>📅 Até 24h antes dos jogos: multa de 4.000 Kz.</div>
          <div>⏱️ Após lançamento da lista / antes do jogo: multa de 14.500 Kz.</div>
          <div>🌙 Depois da 00h00 (campo completo): multa de 28.000 Kz.</div>
        </div>
      </Dialog>

      {/* Admin functions */}
      <Dialog
        open={isAdminMode && showAdminMenu}
        onClose={() => setShowAdminMenu(false)}
        title={<span className="lime">Funções de Administração</span>}
        actions={<button className="btn btn-ghost lime" onClick={() => setShowAdminMenu(false)}>Fechar</button>}
      >
        <p className="muted">Gerencia as regras de inscrições abertas às Quintas 15:00 ou simula uma lista completa.</p>
        <label className="switch-row">
          <div>
            <div className="strong">Forçar Abertura</div>
            <div className="muted small">Bypass horário (Quintas 15:00)</div>
          </div>
          <input type="checkbox" className="switch" checked={store.isScheduleBypassed}
            onChange={(e) => store.setScheduleBypassed(e.target.checked)} />
        </label>
        <button className="btn btn-teal btn-block" onClick={() => {
          setShowAdminMenu(false);
          store.loadSamplePlayers()
            .then(() => toast('Lista de exemplo carregada (35 jogadores)', 'success'))
            .catch((e) => toast(e instanceof Error ? e.message : 'Erro.', 'error'));
        }}><Icon name="refresh" size={18} /> Simular 35 Jogadores</button>
        <div className="row gap">
          <button className="btn btn-coral grow" onClick={() => {
            setShowAdminMenu(false);
            store.clearAll().then(() => toast('Lista de inscritos limpa.'));
          }}>Limpar Inscritos</button>
          <button className="btn btn-coral-soft grow" onClick={() => {
            setShowAdminMenu(false);
            store.clearWinners().then(() => toast('Hall of Fame redefinido.'));
          }}>Limpar Fama</button>
        </div>
        <button className="btn btn-outline btn-block" onClick={() => { setShowAdminMenu(false); onSignOut(); }}>
          <Icon name="logout" size={16} /> Terminar Sessão
        </button>
      </Dialog>

      {/* Role mode */}
      <Dialog
        open={showRoleDialog}
        onClose={() => setShowRoleDialog(false)}
        title="Modo de Acesso"
        actions={<button className="btn btn-ghost" onClick={() => setShowRoleDialog(false)}>Fechar</button>}
      >
        <p className="muted">Alterna entre a visão completa de Administrador e a visão simplificada de Utilizador:</p>
        <button className={`role-option${isAdminMode ? ' selected lime-border' : ''}`} onClick={() => {
          store.setAdminMode(true); setShowRoleDialog(false); toast('Modo Administrador ativado 🛡️');
        }}>
          <Icon name="shield" className="lime" />
          <div className="grow">
            <div className="strong">Modo Administrador</div>
            <div className="muted small">Acesso total: inscrições, pré-fixar duplas, sortear duplas e campos, Bot WA e Clube.</div>
          </div>
          {isAdminMode && <Icon name="check" className="lime" />}
        </button>
        <button className={`role-option${!isAdminMode ? ' selected teal-border' : ''}`} onClick={() => {
          store.setAdminMode(false); setShowRoleDialog(false); toast('Modo Utilizador ativado 👤');
        }}>
          <Icon name="person" className="teal" />
          <div className="grow">
            <div className="strong">Modo Utilizador</div>
            <div className="muted small">Apenas permite inscrever-se e consultar as duplas após o sorteio.</div>
          </div>
          {!isAdminMode && <Icon name="check" className="teal" />}
        </button>
      </Dialog>
    </div>
  );
}
