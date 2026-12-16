// "Clube" tab — port of ClubTab.kt: athlete registration, Hall of Fame,
// club rules and payment details.
import { useEffect, useRef, useState, type ReactNode } from 'react';
import multicaixa from '../assets/multicaixa.webp';
import { deleteLocalImage, resolveImage, saveLocalImage } from '../lib/localImages';
import type { Category, Winner } from '../lib/types';
import { copyToClipboard } from '../lib/whatsapp';
import { usePadel } from '../state/PadelStore';
import { CategoryPicker } from '../ui/CategoryPicker';
import { Icon } from '../ui/Icon';
import { useToast } from '../ui/Toast';

export type ClubSubTab = 'registo' | 'fama' | 'regras' | 'pagar';
const SUBS: { id: ClubSubTab; label: string }[] = [
  { id: 'registo', label: 'Registo' },
  { id: 'fama', label: 'Fama' },
  { id: 'regras', label: 'Regras' },
  { id: 'pagar', label: 'Pagar' },
];

export function ClubTab({ sub, onSubChange, onSignOut }: { sub: ClubSubTab; onSubChange: (s: ClubSubTab) => void; onSignOut: () => void }) {
  return (
    <div className="stack">
      <div className="subtabs" role="tablist">
        {SUBS.map((s) => (
          <button key={s.id} role="tab" aria-selected={sub === s.id} className={sub === s.id ? 'active' : ''} onClick={() => onSubChange(s.id)}>
            {s.label}
          </button>
        ))}
      </div>
      {sub === 'registo' && <ProfileRegistration onSignOut={onSignOut} />}
      {sub === 'fama' && <FameTab />}
      {sub === 'regras' && <RulesTab />}
      {sub === 'pagar' && <PaymentsTab />}
    </div>
  );
}

function ProfileRegistration({ onSignOut }: { onSignOut: () => void }) {
  const { profile, user, saveAthleteProfile } = usePadel();
  const toast = useToast();
  const isPhoneDisplay = !user.email && !!user.phoneNumber;
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [category, setCategory] = useState<Category>('Masculino');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setFullName(profile?.fullName ?? user.displayName ?? '');
    setEmail(profile?.email ?? user.email ?? '');
    setPhone(profile?.whatsappPhone ?? user.phoneNumber ?? '');
    setCategory(profile?.category ?? 'Masculino');
  }, [profile, user]);

  const save = async () => {
    setSaving(true);
    try {
      await saveAthleteProfile({
        fullName, whatsappPhone: phone, category,
        position: profile?.position ?? 'Ambos', level: profile?.level ?? 'Intermédio', email,
      });
      toast('Registo guardado na nuvem!', 'success');
    } catch (e) {
      toast(e instanceof Error ? e.message : 'Erro ao guardar perfil.', 'error');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="narrow stack">
      <div>
        <div className="label lime">REGISTO SIMPLIFICADO</div>
        <div className="muted small">Apenas nome completo, e-mail e WhatsApp para te inscreveres com 1 toque.</div>
      </div>
      <form className="card stack" onSubmit={(e) => { e.preventDefault(); void save(); }}>
        {(user.email || isPhoneDisplay) && (
          <div className="row gap-xs teal small">
            <Icon name="shield" size={18} />
            {user.email ? `E-mail associado: ${user.email}` : `Telemóvel associado: ${user.phoneNumber}`}
          </div>
        )}
        <label className="field">
          <span>Nome Completo</span>
          <div className="input-icon"><Icon name="person" size={18} />
            <input placeholder="Digite seu nome completo" value={fullName} onChange={(e) => setFullName(e.target.value)} autoComplete="name" /></div>
        </label>
        <label className="field">
          <span>E-mail</span>
          <div className="input-icon"><Icon name="email" size={18} />
            <input type="email" placeholder="Digite seu e-mail" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" /></div>
        </label>
        <label className="field">
          <span>WhatsApp</span>
          <div className="input-icon"><Icon name="phone" size={18} />
            <input type="tel" inputMode="tel" placeholder="Digite seu WhatsApp (ex: 923423061)" value={phone} onChange={(e) => setPhone(e.target.value)} autoComplete="tel" /></div>
        </label>
        <div className="field"><span>Categoria:</span><CategoryPicker value={category} onChange={setCategory} /></div>
        <button className="btn btn-lime btn-lg" type="submit" disabled={saving}>
          {saving ? 'A guardar...' : profile ? 'Atualizar Registo' : 'Concluir Registo'}
        </button>
      </form>
      <button className="btn btn-outline coral btn-block" onClick={onSignOut}><Icon name="logout" size={18} /> Terminar Sessão</button>
    </div>
  );
}

function RuleCard({ title, color, children }: { title: string; color: string; children: ReactNode }) {
  return (
    <section className={`card rule-card ${color}-border`}>
      <div className={`strong ${color}`}>{title}</div>
      <hr />
      <div className="rule-text">{children}</div>
    </section>
  );
}

function RulesTab() {
  return (
    <div className="narrow stack">
      <div className="label lime">REGRAS JORNADA - MISSA DE SÁBADO</div>
      <RuleCard title="1. HORÁRIO E CONCENTRAÇÃO" color="lime">
        <p>O horário oficial dos jogos é a partir das <b className="lime">10:30</b>.</p>
        <p>A concentração dos atletas e verificação de presenças deve ser feita obrigatoriamente até às <b className="lime">10:15</b>.</p>
      </RuleCard>
      <RuleCard title="2. ATRASOS DE GRUPO" color="gold">
        <p>Atrasos no dia do jogo deverão ser comunicados exclusivamente via <b>TELEFONE</b>.</p>
        <p>Nota importante: a partir das <b className="gold">10:15</b> já não estaremos atentos ao feed de conversa ou mensagens no Grupo de conversação.</p>
        <p>Todo participante que esteja atrasado será substituído(a) pelo(a) suplente que se encontrar no clube. Em caso de o(a) jogador(a) inscrito(a), encontre o(a) suplente já em campo, o jogador(a) inscrito(a) perde automaticamente o seu lugar.</p>
      </RuleCard>
      <RuleCard title="3. POLÍTICA DE CANCELAMENTO & MULTAS" color="coral">
        <p>O cancelamento da tua inscrição está estritamente sujeito a multas financeiras:</p>
        <p><b>❌ Cancelamento até 24 Horas antes </b>do horário dos jogos:<br /><b className="coral">Multa de 4.000 Kz.</b></p>
        <p><b>❌ Cancelamento após o lançamento da lista </b>e até antes do início dos jogos:<br /><b className="coral">Multa de 14.500 Kz.</b></p>
        <p><b>❌ Desistência depois da 00h00 </b>sujeito a pagamento do valor completo de um campo:<br /><b className="coral">Multa de 28.000 Kz.</b></p>
      </RuleCard>
    </div>
  );
}

function PaymentsTab() {
  const toast = useToast();
  const iban = 'AO06 0060 0148 0100 3690 7428 8';
  return (
    <div className="narrow stack">
      <div>
        <div className="label lime">DADOS DE PAGAMENTO</div>
        <div className="muted small">Utiliza as informações abaixo para regularizar as tuas quotas, inscrições e multas regulamentares para o fundo oficial do Tá Cuiar Padel Team.</div>
      </div>
      <section className="card stack teal-border">
        <div className="row gap-xs"><Icon name="card" className="teal" /><span className="strong teal">STANDARD BANK</span></div>
        <hr />
        <div>
          <div className="label muted">TITULAR DA CONTA:</div>
          <div className="strong">Sérgio Vânio Guerreiro Miranda</div>
        </div>
        <div>
          <div className="label muted">IBAN DE TRANSFERÊNCIA:</div>
          <div className="mono iban">{iban}</div>
        </div>
        <button className="btn btn-teal" onClick={async () => toast((await copyToClipboard(iban.replace(/ /g, ''))) ? 'IBAN Copiado!' : 'Não foi possível copiar.')}>
          <Icon name="copy" size={18} /> Copiar IBAN Completo
        </button>
      </section>
      <section className="card card-row">
        <img src={multicaixa} alt="Multicaixa Express" className="mcx-logo" />
        <div className="grow">
          <div className="strong">MULTICAIXA EXPRESS</div>
          <div className="lime strong">Telemóvel: 923 423 061</div>
          <div className="muted small">Aceita transferências diretas via Express.</div>
        </div>
        <button className="icon-btn" title="Copiar Telemóvel" aria-label="Copiar Telemóvel"
          onClick={async () => toast((await copyToClipboard('923423061')) ? 'Telemóvel Copiado!' : 'Não foi possível copiar.')}>
          <Icon name="copy" className="teal" />
        </button>
      </section>
    </div>
  );
}

function FameTab() {
  const { winners, addWinner, removeWinner } = usePadel();
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const [title, setTitle] = useState('');
  const [p1, setP1] = useState('');
  const [p2, setP2] = useState('');
  const [score, setScore] = useState('');
  const [imageUri, setImageUri] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  const pickPhoto = async (file: File | undefined) => {
    if (!file) return;
    try {
      if (imageUri) deleteLocalImage(imageUri);
      setImageUri(await saveLocalImage(file));
      toast('Foto selecionada com sucesso!');
    } catch (e) {
      toast(e instanceof Error ? e.message : 'Erro ao carregar foto.', 'error');
    }
  };

  const submit = async () => {
    if (!p1.trim() || !p2.trim()) {
      toast('Por favor introduz o nome de ambos os jogadores!');
      return;
    }
    try {
      await addWinner({
        title: title.trim() || 'Super Campeões', date: 'Lançado no Sábado',
        p1: p1.trim(), p2: p2.trim(), score: score.trim() || 'Vencedores', imageUri,
      });
      toast('Campeões gravados com sucesso!', 'success');
      setTitle(''); setP1(''); setP2(''); setScore(''); setImageUri(null); setOpen(false);
    } catch (e) {
      toast(e instanceof Error ? e.message : 'Erro ao gravar.', 'error');
    }
  };

  return (
    <div className="stack">
      <div className="row between">
        <div>
          <div className="label gold">HALL OF FAME 🏆</div>
          <div className="muted small">Celebração das lendas e vencedores da Missa.</div>
        </div>
        <button className="btn btn-gold" onClick={() => setOpen(!open)}>{open ? 'Fechar' : 'Subir Campeão'}</button>
      </div>

      {open && (
        <form className="card stack gold-border" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
          <div className="label lime">REGISTAR NOVOS VENCEDORES</div>
          <input className="input" placeholder="Nome da Final (ex: Missa A - Campo 4)" value={title} onChange={(e) => setTitle(e.target.value)} />
          <div className="row gap">
            <input className="input grow" placeholder="Jogador 1" value={p1} onChange={(e) => setP1(e.target.value)} />
            <input className="input grow" placeholder="Jogador 2" value={p2} onChange={(e) => setP2(e.target.value)} />
          </div>
          <input className="input" placeholder="Resultado (ex: 6-4)" value={score} onChange={(e) => setScore(e.target.value)} />
          <div className="row gap">
            <input ref={fileInput} type="file" accept="image/*" hidden onChange={(e) => void pickPhoto(e.target.files?.[0])} />
            <button type="button" className="btn btn-outline grow" onClick={() => fileInput.current?.click()}>
              <Icon name="camera" size={18} /> {imageUri ? 'Com Foto' : 'Foto'}
            </button>
            <button type="submit" className="btn btn-lime grow">Adicionar Lendas</button>
          </div>
        </form>
      )}

      {winners.length === 0 ? (
        <p className="muted">Sem registros no Hall of Fame.</p>
      ) : (
        <div className="fame-grid">
          {winners.map((w) => <WinnerCard key={w.docId} winner={w} onDelete={() => { deleteLocalImage(w.imageUri); void removeWinner(w); }} />)}
        </div>
      )}
    </div>
  );
}

function WinnerCard({ winner, onDelete }: { winner: Winner; onDelete: () => void }) {
  const src = resolveImage(winner.imageUri);
  return (
    <article className="card winner-card">
      <div className="winner-media">
        {src ? <img src={src} alt="Foto dos Vencedores" /> : (
          <div className="winner-placeholder">
            <Icon name="trophy" size={48} className="gold" />
            <div className="label lime">TÁ CUIAR PADEL TEAM</div>
          </div>
        )}
        <button className="icon-btn winner-delete" title="Remover do Hall of Fame" aria-label="Remover do Hall of Fame" onClick={onDelete}>
          <Icon name="delete" size={18} />
        </button>
        <span className="score-badge">{winner.score}</span>
      </div>
      <div className="winner-info">
        <div className="strong">{winner.title}</div>
        <div className="muted small">{winner.date}</div>
        <hr />
        <div className="row gap-xs"><Icon name="star" size={16} className="gold" /><span className="strong">{winner.player1} &amp; {winner.player2}</span></div>
      </div>
    </article>
  );
}
