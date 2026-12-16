// "Missa" tab — port of DashboardTab in DashboardAndInscriptions.kt.
import { useEffect, useState } from 'react';
import { getCountdownString, getNextSaturdayDate } from '../lib/schedule';
import { MAX_CONFIRMED } from '../lib/types';
import { usePadel } from '../state/PadelStore';
import { Icon } from '../ui/Icon';
import { useToast } from '../ui/Toast';

interface Props {
  onGoToRegister: () => void;
  onGoToDuplas: () => void;
  onGoToProfile: () => void;
  onGoToBot: () => void;
  onGoToRules: () => void;
}

export function DashboardTab({ onGoToRegister, onGoToDuplas, onGoToProfile, onGoToBot, onGoToRules }: Props) {
  const { players, profile, isOpen, isAdminMode, draw, enrollSelfFromProfile } = usePadel();
  const toast = useToast();
  const [countdown, setCountdown] = useState(getCountdownString);
  const [nextSaturday, setNextSaturday] = useState(getNextSaturdayDate);

  useEffect(() => {
    const t = setInterval(() => {
      setCountdown(getCountdownString());
      setNextSaturday(getNextSaturdayDate());
    }, 30_000);
    return () => clearInterval(t);
  }, []);

  const confirmedCount = Math.min(players.length, MAX_CONFIRMED);
  const reserveCount = Math.max(players.length - MAX_CONFIRMED, 0);
  const vacant = MAX_CONFIRMED - confirmedCount;
  const myIndex = profile ? players.findIndex((p) => p.name.toLowerCase() === profile.fullName.toLowerCase()) : -1;

  const enrollSelf = () =>
    enrollSelfFromProfile()
      .then(() => toast(`${profile?.fullName} inscrito!`, 'success'))
      .catch((e) => toast(e instanceof Error ? e.message : 'Erro ao inscrever.', 'error'));

  return (
    <div className="dash-grid">
      {/* Profile / welcome banner */}
      <section className="span-2">
        {!profile ? (
          isAdminMode ? (
            <button className="card card-cta lime-border" onClick={onGoToProfile}>
              <Icon name="personAdd" size={28} className="lime" />
              <div className="grow left">
                <div className="strong">Completa o teu Registo de Atleta</div>
                <div className="muted small">Guarda o teu nome, WhatsApp e categoria para te inscreveres com 1 toque.</div>
              </div>
              <Icon name="arrow" className="lime" />
            </button>
          ) : (
            <div className="card card-row teal-border">
              <span className="emoji-xl">🎾</span>
              <div className="grow">
                <div className="strong">Bem-vindo à Missa de Sábado</div>
                <div className="muted small">
                  {draw.hasCompletedDraw
                    ? 'Sorteio concluído! Já podes consultar as duplas e campos.'
                    : 'Inscreve-te na aba Inscrições. As duplas aparecem após o sorteio.'}
                </div>
              </div>
            </div>
          )
        ) : (
          <div className="card card-row teal-border">
            <div className="grow">
              <div className="label teal">ATLETA REGISTADO</div>
              <div className="strong">{profile.fullName} ({profile.category})</div>
              <div className="small">
                {myIndex >= 0 && myIndex < MAX_CONFIRMED
                  ? `✅ Confirmado na vaga #${myIndex + 1}/32 para Sábado`
                  : myIndex >= MAX_CONFIRMED
                    ? `⏳ Reserva R${myIndex - 31} para Sábado`
                    : `📱 WhatsApp: ${profile.whatsappPhone}`}
              </div>
            </div>
            {myIndex < 0 && isOpen && <button className="btn btn-teal" onClick={enrollSelf}>Inscrever-me</button>}
          </div>
        )}
      </section>

      {/* Next match */}
      <section className="card hero-card">
        <div className="label lime">PRÓXIMO ENCONTRO</div>
        <div className="hero-title">{nextSaturday}</div>
        <div className="row gap-xs muted"><Icon name="clock" size={16} /> Início: 10:30 (Concentração 10:15)</div>
      </section>

      {/* Countdown */}
      <section className="card center-card">
        <div className="label muted">CONTAGEM DECRESCENTE</div>
        <div className="countdown">{countdown}</div>
        <div className="muted small">Jogos disputados todos os Sábados</div>
      </section>

      {/* Open / closed */}
      <section className={`card card-row ${isOpen ? 'lime-border' : 'coral-border'}`}>
        <Icon name={isOpen ? 'lockOpen' : 'lock'} size={30} className={isOpen ? 'lime' : 'coral'} />
        <div className="grow">
          <div className="strong">{isOpen ? 'Inscrições Prontas! ✅' : 'Inscrições Fechadas! 🔑'}</div>
          <div className="muted small">{isOpen ? 'Podes registar o teu nome para a missa.' : 'Inscrições abrem às Quintas-feiras às 15:00.'}</div>
        </div>
      </section>

      {/* Stats */}
      <section className="card">
        <div className="label muted">ESTADO DAS INSCRIÇÕES</div>
        <div className="row between end">
          <div>
            <div className="stat lime">{confirmedCount} / 32</div>
            <div className="muted small">Confirmados</div>
          </div>
          {reserveCount > 0 ? (
            <div className="right">
              <div className="stat gold">+{reserveCount}</div>
              <div className="muted small">Na Fila de Espera</div>
            </div>
          ) : (
            <div className="right">
              <div className="stat teal">{vacant}</div>
              <div className="muted small">Vagas Restantes</div>
            </div>
          )}
        </div>
        <div className="progress" role="progressbar" aria-valuemin={0} aria-valuemax={32} aria-valuenow={confirmedCount}>
          <div style={{ width: `${(confirmedCount / 32) * 100}%` }} />
        </div>
        <div className="row gap">
          <button className="btn btn-lime grow" onClick={onGoToRegister}>
            <Icon name="list" size={18} /> {isOpen ? 'Inscrições' : 'Ver Lista'}
          </button>
          {isAdminMode ? (
            <button className="btn btn-wa grow" onClick={onGoToBot}><Icon name="chat" size={18} /> Bot WA</button>
          ) : (
            <button className="btn btn-teal grow" onClick={onGoToDuplas}>
              <Icon name={draw.hasCompletedDraw ? 'groups' : 'lock'} size={18} /> {draw.hasCompletedDraw ? 'Ver Duplas' : 'Sorteio'}
            </button>
          )}
        </div>
      </section>

      {isAdminMode && (
        <button className="card card-cta coral-border span-2" onClick={onGoToRules}>
          <Icon name="gavel" size={24} className="coral" />
          <div className="grow left">
            <div className="label coral">REGULAMENTO & MULTAS</div>
            <div className="muted small">Atrasos e cancelamentos tardios estão sujeitos a penalizações. Lê as regras.</div>
          </div>
          <Icon name="info" className="coral" />
        </button>
      )}
    </div>
  );
}
