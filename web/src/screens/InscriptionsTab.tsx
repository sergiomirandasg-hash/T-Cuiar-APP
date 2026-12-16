// "Inscrições" tab — port of InscriptionsTab / PlayerRowItem / PreFixPartnerDialog.
import { useState } from 'react';
import { getNextOpeningDateTime } from '../lib/schedule';
import { MAX_CONFIRMED, type Category, type Player } from '../lib/types';
import { usePadel } from '../state/PadelStore';
import { CategoryPicker, categoryLabel } from '../ui/CategoryPicker';
import { Dialog } from '../ui/Dialog';
import { Icon } from '../ui/Icon';
import { useToast } from '../ui/Toast';

export function InscriptionsTab({ onRemove }: { onRemove: (p: Player) => void }) {
  const store = usePadel();
  const { players, profile, isOpen, isAdminMode } = store;
  const toast = useToast();
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [category, setCategory] = useState<Category>('Masculino');
  const [busy, setBusy] = useState(false);
  const [pairingPlayer, setPairingPlayer] = useState<Player | null>(null);

  const isQueueFull = players.length >= MAX_CONFIRMED;
  const confirmed = players.slice(0, MAX_CONFIRMED);
  const reserves = players.slice(MAX_CONFIRMED);
  const fail = (e: unknown) => toast(e instanceof Error ? e.message : 'Erro.', 'error');

  const submit = async () => {
    setBusy(true);
    try {
      const added = await store.addPlayer(name, category, phone.trim() || null);
      toast(`${added} inscrito em ${category}!`, 'success');
      setName('');
      setPhone('');
    } catch (e) {
      fail(e);
    } finally {
      setBusy(false);
    }
  };

  const partnerNameOf = (p: Player) =>
    (p.fixedPartnerId && players.find((x) => x.docId === p.fixedPartnerId)?.name) || p.fixedPartnerName || null;

  const row = (p: Player, label: string, isReserve: boolean) => {
    const partner = partnerNameOf(p);
    return (
      <li key={p.docId} className={`player-row${isReserve ? ' reserve' : ''}`}>
        <span className={`slot-badge${isReserve ? ' gold-bg' : ''}`}>{label}</span>
        <div className="grow min0">
          <div className="strong ellipsis">{p.name}</div>
          <div className="small row gap-xs wrap">
            <span className={p.category === 'Feminino' ? 'pink' : 'blue'}>{categoryLabel(p.category)}</span>
            {partner && <><span className="muted">•</span><span className="teal row gap-xxs"><Icon name="lock" size={12} /> Fixa c/ {partner}</span></>}
          </div>
        </div>
        {isAdminMode && (
          <div className="row">
            {p.fixedPartnerId ? (
              <button className="icon-btn" title="Separar dupla" aria-label="Separar dupla"
                onClick={() => store.unlinkFixedPartner(p).then(() => toast('Dupla separada com sucesso!')).catch(fail)}>
                <Icon name="linkOff" className="gold" />
              </button>
            ) : (
              <button className="icon-btn" title="Pré-fixar dupla" aria-label="Pré-fixar dupla" onClick={() => setPairingPlayer(p)}>
                <Icon name="link" className="teal" />
              </button>
            )}
            <button className="icon-btn" title="Cancelar inscrição" aria-label="Cancelar inscrição" onClick={() => onRemove(p)}>
              <Icon name="close" className="coral" />
            </button>
          </div>
        )}
      </li>
    );
  };

  return (
    <div className="two-col">
      <section className="card form-card">
        <div className="row between">
          <div className="label lime">NOVA INSCRIÇÃO</div>
          {isOpen && profile && (
            <button className="link teal row gap-xxs" onClick={() =>
              store.enrollSelfFromProfile().then(() => toast(`${profile.fullName} inscrito!`, 'success')).catch(fail)}>
              <Icon name="person" size={16} /> Usar o meu Registo
            </button>
          )}
        </div>

        {isOpen ? (
          <form className="stack" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
            <input className="input" placeholder="Nome Completo do Jogador" value={name} onChange={(e) => setName(e.target.value)} autoComplete="off" />
            <div className="row gap">
              <input className="input grow" type="tel" inputMode="tel" placeholder="WhatsApp (opcional, ex: 923...)" value={phone} onChange={(e) => setPhone(e.target.value)} />
              <button className="btn btn-lime" type="submit" disabled={busy || !name.trim()}>{isQueueFull ? '+ Reserva' : 'Inscrever'}</button>
            </div>
            <div className="row gap wrap">
              <span className="muted small">Categoria:</span>
              <CategoryPicker value={category} onChange={setCategory} />
            </div>
            <div className={`small ${isQueueFull ? 'gold' : 'teal'}`}>
              {isQueueFull
                ? 'Nota: Lotação de 32 atingida. Esta inscrição entrará na lista de RESERVAS.'
                : `Disponível: Inscrição entra na LISTA PRINCIPAL (Vaga #${players.length + 1}/32).`}
            </div>
          </form>
        ) : (
          <div className="closed-box">
            <div className="row gap-xs coral strong"><Icon name="lock" size={18} /> INSCRIÇÕES FECHADAS temporariamente</div>
            <div className="muted small">As inscrições abrem automaticamente todas as quintas-feiras a partir das 15h00.</div>
            <div className="small lime">Próxima Abertura: {getNextOpeningDateTime()}</div>
          </div>
        )}
      </section>

      <section className="list-col">
        <div className="label muted">LISTA DE JOGADORES (Total: {players.length})</div>
        {players.length === 0 ? (
          <div className="empty">
            <Icon name="list" size={48} />
            <div className="strong">Lista Inicial Vazia</div>
            <div className="muted small">
              {isAdminMode
                ? 'Introduz o teu nome acima, usa o Bot WhatsApp para colar uma lista, ou simula 35 jogadores nas definições.'
                : 'Introduz o teu nome acima para garantir a tua vaga na Missa de Sábado.'}
            </div>
          </div>
        ) : (
          <>
            <div className="label lime">LISTA PRINCIPAL (MÁX 32)</div>
            <ul className="player-list">{confirmed.map((p, i) => row(p, `${i + 1}`, false))}</ul>
            {reserves.length > 0 && (
              <>
                <div className="label gold">FILA DE SUPLENTES / RESERVAS</div>
                <ul className="player-list">{reserves.map((p, i) => row(p, `R${i + 1}`, true))}</ul>
              </>
            )}
          </>
        )}
      </section>

      {isAdminMode && pairingPlayer && (
        <PreFixPartnerDialog
          anchor={pairingPlayer}
          allPlayers={players}
          onClose={() => setPairingPlayer(null)}
          onSelect={(partner) => {
            const p1 = pairingPlayer;
            setPairingPlayer(null);
            store.linkFixedPartner(p1, partner).then(() => toast(`${p1.name} e ${partner.name} pré-fixados!`, 'success')).catch(fail);
          }}
        />
      )}
    </div>
  );
}

export function PreFixPartnerDialog({ anchor, allPlayers, onClose, onSelect }: {
  anchor: Player;
  allPlayers: Player[];
  onClose: () => void;
  onSelect: (p: Player) => void;
}) {
  const candidates = allPlayers.filter((p) => !p.fixedPartnerId && p.docId !== anchor.docId);
  const reserveIds = new Set(allPlayers.slice(MAX_CONFIRMED).map((p) => p.docId));
  return (
    <Dialog open onClose={onClose} title={<span className="lime">Pré-Fixar Dupla 🔒</span>}
      actions={<button className="btn btn-ghost" onClick={onClose}>Cancelar</button>}>
      <p className="muted small">
        Escolhe o parceiro para <b>{anchor.name}</b> ({anchor.category}) ficar garantido antes do sorteio (Masculino, Feminino ou Misto):
      </p>
      {candidates.length === 0 ? (
        <p className="muted">Não há outros jogadores livres sem dupla no momento.</p>
      ) : (
        <ul className="pick-list">
          {candidates.map((c) => {
            const kind = c.category !== anchor.category ? 'Dupla Mista' : c.category === 'Feminino' ? 'Dupla Feminina' : 'Dupla Masculina';
            return (
              <li key={c.docId}>
                <button className="pick-item" onClick={() => onSelect(c)}>
                  <div className="grow left">
                    <div className="strong">{c.name}</div>
                    <div className="muted small">{c.category} • {kind}{reserveIds.has(c.docId) ? ' • Reserva' : ''}</div>
                  </div>
                  <Icon name="link" className="teal" />
                </button>
              </li>
            );
          })}
        </ul>
      )}
    </Dialog>
  );
}
