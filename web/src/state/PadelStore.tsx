// App state & actions — web port of PadelViewModel.kt.

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import type { BotDecision } from '../ai/botTypes';
import type { AppUser } from '../data/auth';
import type { Backend } from '../data/backend';
import type { InscriptionInput } from '../data/repository';
import {
  emptyDraw, generatePairings, getAssignedCourtMap, restoreDraw, serializeDraw, shuffleCourts,
  swapPlayers as swapInDraw, syncDrawWithPlayers, type DrawState, type SerializedDraw,
} from '../lib/pairing';
import { areInscriptionsOpen as scheduleOpen } from '../lib/schedule';
import {
  normalizeName,
  type AthleteProfile, type BotChatMessage, type Category, type Level, type Player, type Position, type UiState, type Winner,
} from '../lib/types';
import { buildFullInscriptionsWhatsAppList, computeSaturdayDateString } from '../lib/whatsapp';

const SAMPLE_PLAYERS: [string, Category, string][] = [
  ['Ana Silva', 'Feminino', '923100001'], ['Maria Guerreiro', 'Feminino', '923100002'],
  ['Clara Lopes', 'Feminino', '923100003'], ['Rita Fonseca', 'Feminino', '923100004'],
  ['Sofia Bento', 'Feminino', '923100005'], ['Juliana Castro', 'Feminino', '923100006'],
  ['Joana Rebelo', 'Feminino', '923100007'], ['Inês Ramos', 'Feminino', '923100008'],
  ['Mariana Costa', 'Feminino', '923100009'], ['Beatriz Lima', 'Feminino', '923100010'],
  ['Carolina Santos', 'Feminino', '923100011'], ['Diana Oliveira', 'Feminino', '923100012'],
  ['Filipa Mendes', 'Feminino', '923100013'], ['Joana Pinto', 'Feminino', '923100014'],
  ['Marta Fernandes', 'Feminino', '923100015'], ['Gabriela Castro', 'Feminino', '923100016'],
  ['Ivan Silva', 'Masculino', '923200001'], ['José Carlos', 'Masculino', '923200002'],
  ['João Paulo', 'Masculino', '923200003'], ['Rui Santos', 'Masculino', '923200004'],
  ['Miguel Oliveira', 'Masculino', '923200005'], ['Luís Fernandes', 'Masculino', '923200006'],
  ['Bruno Santos', 'Masculino', '923200007'], ['Tiago Pinto', 'Masculino', '923200008'],
  ['Nuno Martins', 'Masculino', '923200009'], ['Vasco Lima', 'Masculino', '923200010'],
  ['Jorge Rocha', 'Masculino', '923200011'], ['Gonçalo Rebelo', 'Masculino', '923200012'],
  ['Filipe Abreu', 'Masculino', '923200013'], ['José Neto', 'Masculino', '923200014'],
  ['Nelson Varela', 'Masculino', '923200015'], ['André Cruz', 'Masculino', '923200016'],
  ['Rafael Neves', 'Masculino', '923300001'], ['Daniel Marques', 'Masculino', '923300002'],
  ['Patrícia Cruz', 'Feminino', '923300003'],
];

function errorMessage(e: unknown, fallback: string): string {
  return e instanceof Error && e.message ? e.message : fallback;
}

function readJson<T>(key: string): T | null {
  try {
    const raw = localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : null;
  } catch {
    return null;
  }
}

export interface PadelStore {
  backend: Backend;
  user: AppUser;
  profileState: UiState<AthleteProfile | null>;
  profile: AthleteProfile | null;
  playersState: UiState<Player[]>;
  players: Player[];
  winnersState: UiState<Winner[]>;
  winners: Winner[];
  botMessages: BotChatMessage[];
  isBotThinking: boolean;
  botError: string | null;
  isScheduleBypassed: boolean;
  isAdminMode: boolean;
  isOpen: boolean;
  draw: DrawState;
  courtMap: Map<string, number>;

  setScheduleBypassed(v: boolean): void;
  setAdminMode(v: boolean): void;
  saveAthleteProfile(input: {
    fullName: string; whatsappPhone: string; category: Category; position?: Position; level?: Level; email?: string | null;
  }): Promise<void>;
  enrollSelfFromProfile(): Promise<void>;
  addPlayer(name: string, category: Category, whatsappPhone?: string | null): Promise<string>;
  removePlayer(player: Player): Promise<void>;
  clearAll(): Promise<void>;
  loadSamplePlayers(): Promise<void>;
  linkFixedPartner(p1: Player, p2: Player): Promise<void>;
  unlinkFixedPartner(player: Player): Promise<void>;
  drawPairs(): void;
  drawCourts(): void;
  swapPlayers(p1: Player, p2: Player): void;
  addWinner(input: { title: string; date: string; p1: string; p2: string; score: string; imageUri: string | null }): Promise<void>;
  removeWinner(winner: Winner): Promise<void>;
  clearWinners(): Promise<void>;
  sendBotPrompt(prompt: string): void;
  markPlayersNotified(ids: string[]): void;
  clearBotHistory(): void;
  dismissBotError(): void;
}

const Ctx = createContext<PadelStore | null>(null);

export function usePadel(): PadelStore {
  const v = useContext(Ctx);
  if (!v) throw new Error('usePadel must be used inside <PadelProvider>');
  return v;
}

export function PadelProvider({ backend, user, children }: { backend: Backend; user: AppUser; children: ReactNode }) {
  const { repo, bot } = backend;
  const uid = user.uid;
  const drawKey = `tcuiar:draw:${uid}`;
  const adminKey = `tcuiar:adminMode:${uid}`;

  const [profileState, setProfileState] = useState<UiState<AthleteProfile | null>>({ status: 'loading' });
  const [profile, setProfile] = useState<AthleteProfile | null>(null);
  const [playersState, setPlayersState] = useState<UiState<Player[]>>({ status: 'loading' });
  const [players, setPlayers] = useState<Player[]>([]);
  const [winnersState, setWinnersState] = useState<UiState<Winner[]>>({ status: 'loading' });
  const [winners, setWinners] = useState<Winner[]>([]);
  const [botMessages, setBotMessages] = useState<BotChatMessage[]>([]);
  const [isBotThinking, setBotThinking] = useState(false);
  const [botError, setBotError] = useState<string | null>(null);
  const [isScheduleBypassed, setScheduleBypassed] = useState(false);
  const [isAdminMode, setAdminModeState] = useState<boolean>(() => readJson<boolean>(adminKey) ?? true);
  const [draw, setDraw] = useState<DrawState>(emptyDraw);
  const [now, setNow] = useState(() => new Date());

  const playersRef = useRef<Player[]>([]);
  const winnersRef = useRef<Winner[]>([]);
  const botMessagesRef = useRef<BotChatMessage[]>([]);
  const profileRef = useRef<AthleteProfile | null>(null);
  const drawRef = useRef<DrawState>(draw);
  const inFlightNames = useRef(new Set<string>());
  const defaultWinnersSeeded = useRef(false);
  const restoredDraw = useRef(false);
  const thinkingRef = useRef(false);

  drawRef.current = draw;

  // Re-evaluate the Thursday 15:00 → Saturday 10:30 window every 30 s.
  useEffect(() => {
    const t = setInterval(() => setNow(new Date()), 30_000);
    return () => clearInterval(t);
  }, []);
  const isOpen = scheduleOpen(now) || isScheduleBypassed;
  const isOpenRef = useRef(isOpen);
  isOpenRef.current = isOpen;

  // ── Subscriptions ──
  useEffect(() => {
    const unsubs = [
      repo.observeProfile(uid, (p) => {
        profileRef.current = p;
        setProfile(p);
        setProfileState({ status: 'success', data: p });
      }, (message) => setProfileState({ status: 'error', message: message || 'Erro ao carregar perfil.' })),

      repo.observeInscriptions(uid, (list) => {
        playersRef.current = list;
        setPlayers(list);
        setPlayersState({ status: 'success', data: list });
        let restored: DrawState | null = null;
        if (!restoredDraw.current) {
          restoredDraw.current = true;
          const saved = readJson<SerializedDraw>(drawKey);
          restored = saved ? restoreDraw(saved, list) : null;
        }
        setDraw((prev) => restored ?? syncDrawWithPlayers(prev, list));
      }, (message) => setPlayersState({ status: 'error', message: message || 'Erro ao carregar inscrições.' })),

      repo.observeWinners(uid, (list) => {
        winnersRef.current = list;
        setWinners(list);
        setWinnersState({ status: 'success', data: list });
        if (list.length === 0 && !defaultWinnersSeeded.current) {
          defaultWinnersSeeded.current = true;
          void (async () => {
            try {
              await repo.addWinner(uid, {
                title: 'Super Finalistas - Campo 4 🏆', date: 'Sábado Passado',
                player1: 'Sérgio Miranda', player2: 'Vânio Guerreiro', score: '6-4', imageUri: null,
              });
              await repo.addWinner(uid, {
                title: 'Campeões da Missa Principal', date: 'Sábado, 9 de Maio',
                player1: 'Ivan Silva', player2: 'José Carlos', score: '6-3', imageUri: null,
              });
            } catch (e) {
              console.warn('Could not seed Hall of Fame', e);
            }
          })();
        }
      }, (message) => setWinnersState({ status: 'error', message: message || 'Erro ao carregar Hall of Fame.' })),

      repo.observeBotMessages(uid, (list) => {
        botMessagesRef.current = list;
        setBotMessages(list);
      }, (message) => setBotError(message || 'Erro ao carregar mensagens do Bot.')),
    ];
    return () => unsubs.forEach((u) => u());
  }, [repo, uid, drawKey]);

  // Persist the draw on this device so a refresh doesn't lose it.
  useEffect(() => {
    if (!restoredDraw.current) return;
    try {
      localStorage.setItem(drawKey, JSON.stringify(serializeDraw(draw)));
    } catch {
      /* storage full — the draw just won't survive a refresh */
    }
  }, [draw, drawKey]);

  const courtMap = useMemo(() => getAssignedCourtMap(draw), [draw]);

  const setAdminMode = useCallback((v: boolean) => {
    setAdminModeState(v);
    localStorage.setItem(adminKey, JSON.stringify(v));
  }, [adminKey]);

  // ── Profile ──
  const saveAthleteProfile: PadelStore['saveAthleteProfile'] = useCallback(async (input) => {
    const email = input.email?.trim() ? input.email.trim() : user.email;
    await repo.saveProfile(uid, {
      fullName: input.fullName,
      whatsappPhone: input.whatsappPhone,
      category: input.category,
      position: input.position ?? 'Ambos',
      level: input.level ?? 'Intermédio',
      email,
    });
  }, [repo, uid, user.email]);

  // ── Inscriptions ──
  const addPlayer = useCallback(async (name: string, category: Category, whatsappPhone?: string | null) => {
    const normalized = normalizeName(name);
    if (!normalized) throw new Error('Por favor, introduza um nome válido.');
    if (!isOpenRef.current) {
      throw new Error('⚠️ Inscrições Fechadas! Abrem apenas às quintas-feiras às 15:00 (Missa de Sábado).');
    }
    const key = normalized.toLowerCase();
    if (inFlightNames.current.has(key)) return normalized;
    inFlightNames.current.add(key);
    try {
      if (playersRef.current.some((p) => normalizeName(p.name).toLowerCase() === key)) {
        throw new Error('Este jogador já se encontra inscrito!');
      }
      await repo.addInscription(uid, { name: normalized, category, whatsappPhone: whatsappPhone || null });
      return normalized;
    } finally {
      inFlightNames.current.delete(key);
    }
  }, [repo, uid]);

  const enrollSelfFromProfile = useCallback(async () => {
    const p = profileRef.current;
    if (!p) throw new Error('Completa primeiro o teu Registo de Atleta no separador Clube.');
    await addPlayer(p.fullName, p.category, p.whatsappPhone);
  }, [addPlayer]);

  const removePlayer = useCallback((player: Player) => repo.removeInscription(uid, player, playersRef.current), [repo, uid]);

  const clearAll = useCallback(async () => {
    setDraw((d) => ({ ...d, hasCompletedDraw: false }));
    await repo.clearAllInscriptions(uid, playersRef.current);
  }, [repo, uid]);

  const loadSamplePlayers = useCallback(async () => {
    setDraw((d) => ({ ...d, hasCompletedDraw: false }));
    await repo.clearAllInscriptions(uid, playersRef.current);
    await repo.addInscriptionsBatch(
      uid,
      SAMPLE_PLAYERS.map(([name, category, whatsappPhone]) => ({ name, category, whatsappPhone }))
    );
  }, [repo, uid]);

  // ── Pairs & draw ──
  const linkFixedPartner = useCallback(async (p1: Player, p2: Player) => {
    await repo.linkFixedPartner(uid, p1, p2, playersRef.current);
    const updated = playersRef.current.map((p) => {
      if (p.docId === p1.docId) return { ...p, fixedPartnerId: p2.docId, fixedPartnerName: p2.name };
      if (p.docId === p2.docId) return { ...p, fixedPartnerId: p1.docId, fixedPartnerName: p1.name };
      if (p.fixedPartnerId === p1.docId || p.fixedPartnerId === p2.docId) return { ...p, fixedPartnerId: null, fixedPartnerName: null };
      return p;
    });
    setDraw((d) => generatePairings(updated, d, d.hasCompletedDraw));
  }, [repo, uid]);

  const unlinkFixedPartner = useCallback(async (player: Player) => {
    await repo.unlinkFixedPartner(uid, player, playersRef.current);
    const updated = playersRef.current.map((p) =>
      p.docId === player.docId || p.docId === player.fixedPartnerId ? { ...p, fixedPartnerId: null, fixedPartnerName: null } : p
    );
    setDraw((d) => generatePairings(updated, d, d.hasCompletedDraw));
  }, [repo, uid]);

  const drawPairs = useCallback(() => setDraw((d) => generatePairings(playersRef.current, d, true)), []);
  const drawCourts = useCallback(() => setDraw((d) => shuffleCourts(d, playersRef.current)), []);
  const swapPlayers = useCallback((p1: Player, p2: Player) => setDraw((d) => swapInDraw(d, p1, p2)), []);

  // ── Hall of Fame ──
  const addWinner: PadelStore['addWinner'] = useCallback(async (w) => {
    await repo.addWinner(uid, { title: w.title, date: w.date, player1: w.p1, player2: w.p2, score: w.score, imageUri: w.imageUri });
  }, [repo, uid]);
  const removeWinner = useCallback((w: Winner) => repo.removeWinner(uid, w.docId), [repo, uid]);
  const clearWinners = useCallback(async () => {
    defaultWinnersSeeded.current = true;
    await repo.clearWinners(uid, winnersRef.current);
  }, [repo, uid]);

  // ── WhatsApp bot ──
  const sendBotPrompt = useCallback((raw: string) => {
    const trimmed = raw.trim();
    if (!trimmed || thinkingRef.current) return;
    thinkingRef.current = true;
    setBotThinking(true);
    setBotError(null);

    void (async () => {
      try {
        await repo.addBotMessage(uid, { sender: 'user', text: trimmed });
        const snapshot = playersRef.current;
        const saturdayDate = computeSaturdayDateString();
        const decision: BotDecision = await bot.processMessage({
          userMessage: trimmed,
          currentUserDisplayName: profileRef.current?.fullName ?? user.displayName ?? user.email,
          saturdayDate,
          isInscriptionsOpen: isOpenRef.current,
          players: snapshot,
          courtLookup: getAssignedCourtMap(drawRef.current),
        });

        let actionSummary: string | null = null;
        let updatedList = snapshot;

        if (decision.actionType === 'ADD_PLAYERS' && decision.playersToAdd.length > 0) {
          const existing = new Set(snapshot.map((p) => p.name.trim().toLowerCase()));
          const fresh: InscriptionInput[] = decision.playersToAdd
            .filter((c) => {
              const n = c.name.trim().toLowerCase();
              if (!n || existing.has(n)) return false;
              existing.add(n);
              return true;
            })
            .map((c) => ({ name: c.name, category: c.category, whatsappPhone: c.phone }));
          if (fresh.length > 0) {
            const count = await repo.addInscriptionsBatch(uid, fresh);
            if (count > 0) {
              actionSummary = `+${count} jogador(es) adicionados à lista de sábado`;
              const t = Date.now();
              updatedList = [
                ...snapshot,
                ...fresh.map((f, idx) => ({
                  docId: `temp_${idx}`, userId: uid, name: f.name, category: f.category,
                  whatsappPhone: f.whatsappPhone ?? null, inscribedAtMs: t + idx, confirmedNotified: false,
                })),
              ];
            }
          } else {
            actionSummary = 'Todos os jogadores mencionados já estavam na lista';
          }
        } else if (decision.actionType === 'CHECK_STATUS' && decision.checkedPlayerName) {
          actionSummary = `Verificação de estado: ${decision.checkedPlayerName}`;
        } else if (decision.actionType === 'GENERATE_LIST' || decision.actionType === 'BROADCAST_CONFIRMATIONS') {
          actionSummary = 'Mensagem WhatsApp pronta a enviar';
        }

        const broadcast = decision.whatsappBroadcastText
          ?? (decision.actionType === 'GENERATE_LIST' || decision.actionType === 'ADD_PLAYERS'
            ? buildFullInscriptionsWhatsAppList(updatedList, saturdayDate)
            : null);

        await repo.addBotMessage(uid, { sender: 'bot', text: decision.reply, actionSummary, whatsappBroadcastText: broadcast });
      } catch (e) {
        console.error('WhatsApp Bot failed', e);
        const msg = errorMessage(e, 'Falha na comunicação com o Bot IA.');
        setBotError(/timeout|timed out|abort/i.test(msg) ? 'O Bot demorou demasiado a responder. Tenta novamente.' : msg);
      } finally {
        thinkingRef.current = false;
        setBotThinking(false);
      }
    })();
  }, [repo, bot, uid, user.displayName, user.email]);

  const markPlayersNotified = useCallback((ids: string[]) => {
    repo.markNotified(uid, ids).catch((e) => console.warn('markNotified failed', e));
  }, [repo, uid]);

  const clearBotHistory = useCallback(() => {
    setBotError(null);
    repo.clearBotMessages(uid, botMessagesRef.current).catch((e) => setBotError(errorMessage(e, 'Erro ao limpar conversa.')));
  }, [repo, uid]);

  const value: PadelStore = {
    backend, user,
    profileState, profile, playersState, players, winnersState, winners,
    botMessages, isBotThinking, botError,
    isScheduleBypassed, isAdminMode, isOpen, draw, courtMap,
    setScheduleBypassed, setAdminMode, saveAthleteProfile, enrollSelfFromProfile,
    addPlayer, removePlayer, clearAll, loadSamplePlayers, linkFixedPartner, unlinkFixedPartner,
    drawPairs, drawCourts, swapPlayers, addWinner, removeWinner, clearWinners,
    sendBotPrompt, markPlayersNotified, clearBotHistory, dismissBotError: () => setBotError(null),
  };

  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}
