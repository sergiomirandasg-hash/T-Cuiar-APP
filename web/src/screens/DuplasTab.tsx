// "Duplas" tab — port of DuplasTab.kt: pre-fixed pairs, animated pair/court
// draw, courts 1-4 (Masculino) and 5-8 (Misto), tap-to-swap for admins.
import { useEffect, useRef, useState } from 'react';
import { pairsForCourt, preFixedPairs } from '../lib/pairing';
import { MAX_CONFIRMED, type Player, type PlayerPair } from '../lib/types';
import { usePadel } from '../state/PadelStore';
import { Dialog } from '../ui/Dialog';
import { Icon } from '../ui/Icon';
import { useToast } from '../ui/Toast';
import { PreFixPartnerDialog } from './InscriptionsTab';

type DrawMode = 'DUPLAS' | 'CAMPOS';
const pick = <T,>(list: T[]): T => list[Math.floor(Math.random() * list.length)];

export function DuplasTab() {
  const store = usePadel();
  const { players, isAdminMode, draw } = store;
  const toast = useToast();
  const [group, setGroup] = useState<'masc' | 'misto'>('masc');
  const [selected, setSelected] = useState<Player | null>(null);
  const [isDrawing, setDrawing] = useState(false);
  const [drawMode, setDrawMode] = useState<DrawMode>('DUPLAS');
  const [progress, setProgress] = useState(0);
  const [roulette, setRoulette] = useState('A baralhar atletas...');
  const [revealGen, setRevealGen] = useState(0);
  const [showPreFix, setShowPreFix] = useState(false);
  const [preFixFirst, setPreFixFirst] = useState<Player | null>(null);
  const timer = useRef<ReturnType<typeof setInterval> | null>(null);

  useEffect(() => () => { if (timer.current) clearInterval(timer.current); }, []);
  useEffect(() => {
    if (!isAdminMode) { setSelected(null); setShowPreFix(false); setPreFixFirst(null); }
  }, [isAdminMode]);

  const active = players.slice(0, MAX_CONFIRMED);
  const fixedPairs = preFixedPairs(players);
  const fail = (e: unknown) => toast(e instanceof Error ? e.message : 'Erro.', 'error');

  const onPlayerClick = (p: Player) => {
    if (!isAdminMode || isDrawing) return;
    if (!selected) setSelected(p);
    else if (selected.docId === p.docId) setSelected(null);
    else {
      store.swapPlayers(selected, p);
      toast(`Troca efetuada: ${selected.name} 🔄 ${p.name}`);
      setSelected(null);
    }
  };

  const runDraw = (mode: DrawMode) => {
    if (players.length === 0) {
      toast(mode === 'DUPLAS' ? 'Inscreve jogadores para sortear as duplas!' : 'Inscreve jogadores para sortear os campos!');
      return;
    }
    if (isDrawing) return;
    setSelected(null);
    setDrawMode(mode);
    setDrawing(true);
    setProgress(0);
    const names = active.map((p) => p.name);
    const labels = [...draw.masculinePairs.slice(0, 8), ...draw.mixedPairs.slice(0, 8)].map(([a, b]) => `${a.name} & ${b.name}`);
    const steps = mode === 'DUPLAS' ? 16 : 14;
    let i = 0;
    timer.current = setInterval(() => {
      i++;
      setRoulette(mode === 'DUPLAS'
        ? `Dupla: ${pick(names)} & ${pick(names)}`
        : `Campo ${((i - 1) % 8) + 1} -> ${labels.length ? pick(labels) : pick(names)}`);
      setProgress(i / steps);
      if (i >= steps) {
        clearInterval(timer.current!);
        timer.current = null;
        if (mode === 'DUPLAS') {
          store.drawPairs();
          toast(`Duplas sorteadas! (${fixedPairs.length} fixa(s) mantida(s)) 🎲`, 'success');
        } else {
          store.drawCourts();
          toast('Campos sorteados para os jogos de hoje! 🏟️', 'success');
        }
        setDrawing(false);
        setRevealGen((g) => g + 1);
      }
    }, mode === 'DUPLAS' ? 95 : 90);
  };

  const header = (
    <div className="section-head">
      <div>
        <div className="label lime">DISTRIBUIÇÃO DE DUPLAS & CAMPOS</div>
        <div className="muted small">Sorteios da Missa de Sábado</div>
      </div>
      {isAdminMode ? (
        <div className="row gap">
          <button className="btn btn-lime" disabled={isDrawing} onClick={() => runDraw('DUPLAS')}>
            <Icon name="dice" size={18} className={isDrawing && drawMode === 'DUPLAS' ? 'spin' : ''} />
            {isDrawing && drawMode === 'DUPLAS' ? 'A Sortear...' : 'Sortear Duplas'}
          </button>
          <button className="btn btn-teal" disabled={isDrawing} onClick={() => runDraw('CAMPOS')}>
            <Icon name="grid" size={18} className={isDrawing && drawMode === 'CAMPOS' ? 'spin' : ''} />
            {isDrawing && drawMode === 'CAMPOS' ? 'A Sortear...' : 'Sortear Campos'}
          </button>
        </div>
      ) : (
        <div className="row gap-xs teal small"><Icon name="eye" size={16} /> Modo Utilizador • Consulta pós-sorteio (apenas leitura)</div>
      )}
    </div>
  );

  if (!isAdminMode && !draw.hasCompletedDraw) {
    return (
      <div className="stack">
        <div className="section-head"><div>
          <div className="label lime">DISTRIBUIÇÃO DE DUPLAS & CAMPOS</div>
          <div className="muted small">Sorteios da Missa de Sábado</div>
        </div></div>
        <div className="empty card">
          <Icon name="lock" size={48} className="gold" />
          <div className="strong">Sorteio Ainda Não Realizado</div>
          <div className="muted small">As duplas e os campos ficarão visíveis aqui após o administrador realizar o sorteio.</div>
        </div>
      </div>
    );
  }

  const groupSection = (kind: 'masc' | 'misto') => {
    const isMasc = kind === 'masc';
    const courts = isMasc ? [1, 2, 3, 4] : [5, 6, 7, 8];
    const extra = isMasc ? draw.masculineExtra : draw.mixedExtra;
    const pairs = isMasc ? draw.masculinePairs : draw.mixedPairs;
    return (
      <div className={`court-group${group === kind ? ' is-active' : ''}`}>
        <div className="group-title">{isMasc ? 'Masculino (Campos 1-4)' : 'Misto (Campos 5-8)'}</div>
        <div className="court-grid" key={`${kind}-${revealGen}`}>
          {courts.map((c, idx) => {
            const [a, b] = pairsForCourt(draw, c);
            return (
              <CourtCard key={c} courtNum={c} pairA={a} pairB={b} label={isMasc ? 'Masculino' : 'Misto'}
                fixedIds={draw.fixedPairIds} selected={selected} interactive={isAdminMode}
                onPlayerClick={onPlayerClick} delay={revealGen > 0 ? idx * 110 : 0} />
            );
          })}
        </div>
        {extra && (
          <button className={`card card-row extra-card${selected?.docId === extra.docId ? ' selected' : ''}`}
            disabled={!isAdminMode} onClick={() => onPlayerClick(extra)}>
            <Icon name={selected?.docId === extra.docId ? 'swap' : 'info'} className="gold" />
            <div className="left">
              <div className="label gold">Suplente do Sorteio (Sem Par)</div>
              <div className="strong">{extra.name}</div>
            </div>
          </button>
        )}
        {pairs.length > 8 && (
          <div className="card waiting-card">
            <div className="label gold">Duplas em Fila de Espera ({pairs.length - 8})</div>
            {pairs.slice(8).map(([p1, p2], i) => (
              <div key={`${p1.docId}-${p2.docId}`} className="waiting-row">
                <span className="muted small">Dupla Extra #{i + 1}</span>
                <PlayerChip player={p1} selected={selected?.docId === p1.docId} interactive={isAdminMode} onClick={onPlayerClick} />
                <span className="lime">&</span>
                <PlayerChip player={p2} selected={selected?.docId === p2.docId} interactive={isAdminMode} onClick={onPlayerClick} />
              </div>
            ))}
          </div>
        )}
      </div>
    );
  };

  return (
    <div className="stack">
      {header}

      {isAdminMode && (
        <div className="card">
          <div className="row between">
            <div className="row gap-xs">
              <Icon name="lock" className="teal" />
              <div>
                <div className="strong">Duplas Pré-Fixadas ({fixedPairs.length})</div>
                <div className="muted small">Mantidas juntas antes e durante o sorteio</div>
              </div>
            </div>
            <button className="btn btn-outline teal" onClick={() => {
              if (active.length < 2) toast('Precisas de pelo menos 2 jogadores inscritos.');
              else { setPreFixFirst(null); setShowPreFix(true); }
            }}><Icon name="link" size={16} /> Pré-Fixar</button>
          </div>
          {fixedPairs.length > 0 && (
            <ul className="fixed-list">
              {fixedPairs.map(([p1, p2]) => (
                <li key={p1.docId}>
                  <span>🔒 {p1.name} & {p2.name}</span>
                  <button className="icon-btn sm" aria-label="Remover dupla fixa" title="Remover dupla fixa"
                    onClick={() => store.unlinkFixedPartner(p1).then(() => toast('Dupla separada.')).catch(fail)}>
                    <Icon name="linkOff" size={18} className="coral" />
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      {isDrawing && (
        <div className="card draw-arena">
          <div className="label lime">{drawMode === 'CAMPOS' ? '🏟️ A SORTEAR OS CAMPOS DO DIA...' : '🎲 A SORTEAR AS DUPLAS...'}</div>
          <div className="roulette">{roulette}</div>
          <div className="progress"><div style={{ width: `${progress * 100}%` }} /></div>
        </div>
      )}

      {isAdminMode && selected && !isDrawing && (
        <div className="swap-banner">
          <Icon name="swap" className="lime" />
          <span className="grow">A trocar: <b className="lime">{selected.name}</b>. Toca noutro jogador para trocar.</span>
          <button className="icon-btn sm" aria-label="Cancelar troca" onClick={() => setSelected(null)}><Icon name="close" size={18} /></button>
        </div>
      )}

      {players.length === 0 ? (
        <div className="empty card">
          <Icon name="groups" size={48} />
          <div className="strong">Sem Jogadores Disponíveis</div>
          <div className="muted small">Inscreve jogadores na aba Inscrições ou via Bot WhatsApp para gerar os campos.</div>
        </div>
      ) : !isDrawing && (
        <>
          <div className="subtabs group-tabs" role="tablist">
            <button role="tab" aria-selected={group === 'masc'} className={group === 'masc' ? 'active blue-tab' : ''} onClick={() => setGroup('masc')}>Masculino (Campos 1-4)</button>
            <button role="tab" aria-selected={group === 'misto'} className={group === 'misto' ? 'active pink-tab' : ''} onClick={() => setGroup('misto')}>Misto (Campos 5-8)</button>
          </div>
          <div className="groups">
            {groupSection('masc')}
            {groupSection('misto')}
          </div>
        </>
      )}

      {isAdminMode && showPreFix && !preFixFirst && (
        <Dialog open onClose={() => setShowPreFix(false)} title={<span className="lime">1º Jogador da Dupla Fixa</span>}
          actions={<button className="btn btn-ghost" onClick={() => setShowPreFix(false)}>Fechar</button>}>
          <p className="muted small">Seleciona o primeiro jogador para pré-fixar antes do sorteio:</p>
          {active.filter((p) => !p.fixedPartnerId).length < 2 ? (
            <p className="muted">Não existem pelo menos 2 jogadores livres na lista principal (Top 32).</p>
          ) : (
            <ul className="pick-list">
              {active.filter((p) => !p.fixedPartnerId).map((p) => (
                <li key={p.docId}>
                  <button className="pick-item" onClick={() => setPreFixFirst(p)}>
                    <span className="grow left">{p.name} ({p.category === 'Feminino' ? '♀' : '♂'})</span>
                    <Icon name="arrow" className="lime" />
                  </button>
                </li>
              ))}
            </ul>
          )}
        </Dialog>
      )}
      {isAdminMode && showPreFix && preFixFirst && (
        <PreFixPartnerDialog
          anchor={preFixFirst}
          allPlayers={active}
          onClose={() => { setPreFixFirst(null); setShowPreFix(false); }}
          onSelect={(second) => {
            const first = preFixFirst;
            setPreFixFirst(null);
            setShowPreFix(false);
            store.linkFixedPartner(first, second).then(() => toast(`Dupla pré-fixada: ${first.name} & ${second.name} 🔒`, 'success')).catch(fail);
          }}
        />
      )}
    </div>
  );
}

function CourtCard({ courtNum, pairA, pairB, label, fixedIds, selected, interactive, onPlayerClick, delay }: {
  courtNum: number; pairA?: PlayerPair; pairB?: PlayerPair; label: string; fixedIds: Set<string>;
  selected: Player | null; interactive: boolean; onPlayerClick: (p: Player) => void; delay: number;
}) {
  return (
    <div className={`court-card ${courtNum <= 4 ? 'court-masc' : 'court-misto'}`} style={{ animationDelay: `${delay}ms` }}>
      <div className="court-head">
        <span className="court-num">{courtNum}</span>
        <span className="strong">CAMPO {courtNum}</span>
        <span className={`badge ${courtNum <= 4 ? 'badge-blue' : 'badge-pink'}`}>{label.toUpperCase()}</span>
      </div>
      <div className="court-body">
        <PairSlot label="Dupla A" pair={pairA} fixedIds={fixedIds} selected={selected} interactive={interactive} onPlayerClick={onPlayerClick} />
        <div className="vs">VS</div>
        <PairSlot label="Dupla B" pair={pairB} fixedIds={fixedIds} selected={selected} interactive={interactive} onPlayerClick={onPlayerClick} />
      </div>
    </div>
  );
}

function PairSlot({ label, pair, fixedIds, selected, interactive, onPlayerClick }: {
  label: string; pair?: PlayerPair; fixedIds: Set<string>; selected: Player | null; interactive: boolean; onPlayerClick: (p: Player) => void;
}) {
  if (!pair) return <div className="pair-slot empty-slot"><span className="muted small">Vaga Disponível</span></div>;
  const [a, b] = pair;
  const isFixed = fixedIds.has(a.docId) && fixedIds.has(b.docId) && a.fixedPartnerId === b.docId;
  return (
    <div className={`pair-slot${isFixed ? ' fixed' : ''}`}>
      <div className="row between small"><span className="muted">{label}</span>{isFixed && <span className="teal strong">🔒 FIXA</span>}</div>
      <PlayerChip player={a} selected={selected?.docId === a.docId} interactive={interactive} onClick={onPlayerClick} />
      <span className="amp">&</span>
      <PlayerChip player={b} selected={selected?.docId === b.docId} interactive={interactive} onClick={onPlayerClick} />
    </div>
  );
}

function PlayerChip({ player, selected, interactive, onClick }: { player: Player; selected: boolean; interactive: boolean; onClick: (p: Player) => void }) {
  return (
    <button className={`player-chip ${player.category === 'Feminino' ? 'pink-chip' : 'blue-chip'}${selected ? ' selected' : ''}`}
      disabled={!interactive} onClick={() => onClick(player)} title={interactive ? 'Toca para trocar' : undefined}>
      {player.name}
    </button>
  );
}
