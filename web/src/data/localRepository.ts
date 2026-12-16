// Browser-only backend ("Modo Local"): persists everything in localStorage
// and notifies subscribers synchronously — also across tabs via `storage`.

import type { AthleteProfile, BotChatMessage, Player, Winner } from '../lib/types';
import {
  sanitizeBotMessage, sanitizeInscription, sanitizeWinner, validateProfile,
  type BotMessageInput, type ErrorListener, type InscriptionInput, type Listener,
  type PadelRepository, type ProfileInput, type Unsubscribe, type WinnerInput,
} from './repository';

const PREFIX = 'tcuiar:data:';
type Collection = 'inscriptions' | 'winners' | 'bot_messages';

function newId(): string {
  const bytes = new Uint8Array(15);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789'[b % 62]).join('');
}

export class LocalPadelRepository implements PadelRepository {
  private listeners = new Map<string, Set<() => void>>();
  private lastTs = 0;

  constructor() {
    window.addEventListener('storage', (e) => {
      if (e.key?.startsWith(PREFIX)) this.emit(e.key);
    });
  }

  /** Monotonic timestamp so ordering by createdAt is stable within a batch. */
  private now(): number {
    this.lastTs = Math.max(Date.now(), this.lastTs + 1);
    return this.lastTs;
  }

  private key(uid: string, col?: Collection) {
    return col ? `${PREFIX}${uid}:${col}` : `${PREFIX}${uid}:profile`;
  }

  private read<T>(key: string, fallback: T): T {
    try {
      const raw = localStorage.getItem(key);
      return raw ? (JSON.parse(raw) as T) : fallback;
    } catch {
      return fallback;
    }
  }

  private write(key: string, value: unknown) {
    try {
      localStorage.setItem(key, JSON.stringify(value));
    } catch {
      throw new Error('Armazenamento do navegador cheio. Liberta espaço e tenta novamente.');
    }
    this.emit(key);
  }

  private emit(key: string) {
    this.listeners.get(key)?.forEach((fn) => fn());
  }

  private observe<T>(key: string, compute: () => T, next: Listener<T>): Unsubscribe {
    const fn = () => next(compute());
    let set = this.listeners.get(key);
    if (!set) this.listeners.set(key, (set = new Set()));
    set.add(fn);
    queueMicrotask(fn);
    return () => set!.delete(fn);
  }

  private docs<T>(uid: string, col: Collection): Record<string, T> {
    return this.read<Record<string, T>>(this.key(uid, col), {});
  }

  // ── Profile ──
  observeProfile(uid: string, next: Listener<AthleteProfile | null>, _e: ErrorListener): Unsubscribe {
    const key = this.key(uid);
    return this.observe(key, () => this.read<AthleteProfile | null>(key, null), next);
  }

  async saveProfile(uid: string, input: ProfileInput): Promise<void> {
    const valid = validateProfile(input);
    const key = this.key(uid);
    const existing = this.read<AthleteProfile | null>(key, null);
    const now = this.now();
    const profile: AthleteProfile = {
      ...(existing ?? {}),
      ...valid,
      email: valid.email ?? existing?.email ?? null,
      docId: uid,
      userId: uid,
      createdAt: existing?.createdAt ?? now,
      updatedAt: now,
    };
    this.write(key, profile);
  }

  // ── Inscriptions ──
  observeInscriptions(uid: string, next: Listener<Player[]>, _e: ErrorListener): Unsubscribe {
    const key = this.key(uid, 'inscriptions');
    return this.observe(
      key,
      () => Object.values(this.docs<Player>(uid, 'inscriptions')).sort((a, b) => a.inscribedAtMs - b.inscribedAtMs),
      next
    );
  }

  private mutateInscriptions(uid: string, fn: (docs: Record<string, Player>) => void) {
    const docs = this.docs<Player>(uid, 'inscriptions');
    fn(docs);
    this.write(this.key(uid, 'inscriptions'), docs);
  }

  async addInscription(uid: string, input: InscriptionInput): Promise<string> {
    const clean = sanitizeInscription(input);
    if (!clean) throw new Error('Por favor, introduz um nome válido.');
    const id = newId();
    const now = this.now();
    this.mutateInscriptions(uid, (docs) => {
      docs[id] = {
        docId: id, userId: uid, name: clean.name, category: clean.category,
        whatsappPhone: clean.whatsappPhone ?? null, inscribedAtMs: now, confirmedNotified: false,
        createdAt: now, updatedAt: now,
      };
    });
    return id;
  }

  async addInscriptionsBatch(uid: string, entries: InscriptionInput[], baseTimestampMs = Date.now()): Promise<number> {
    let count = 0;
    const now = this.now();
    this.mutateInscriptions(uid, (docs) => {
      entries.forEach((entry, idx) => {
        const clean = sanitizeInscription(entry);
        if (!clean) return;
        const id = newId();
        docs[id] = {
          docId: id, userId: uid, name: clean.name, category: clean.category,
          whatsappPhone: clean.whatsappPhone ?? null, inscribedAtMs: baseTimestampMs + idx,
          confirmedNotified: false, createdAt: now, updatedAt: now,
        };
        count++;
      });
    });
    return count;
  }

  async linkFixedPartner(uid: string, p1: Player, p2: Player): Promise<void> {
    if (!p1.docId || !p2.docId || p1.docId === p2.docId) throw new Error('Jogadores inválidos para criar dupla.');
    const now = this.now();
    this.mutateInscriptions(uid, (docs) => {
      for (const old of [p1.fixedPartnerId, p2.fixedPartnerId]) {
        if (old && old !== p1.docId && old !== p2.docId && docs[old]) {
          docs[old] = { ...docs[old], fixedPartnerId: null, fixedPartnerName: null, updatedAt: now };
        }
      }
      if (docs[p1.docId]) docs[p1.docId] = { ...docs[p1.docId], fixedPartnerId: p2.docId, fixedPartnerName: p2.name.slice(0, 100), updatedAt: now };
      if (docs[p2.docId]) docs[p2.docId] = { ...docs[p2.docId], fixedPartnerId: p1.docId, fixedPartnerName: p1.name.slice(0, 100), updatedAt: now };
    });
  }

  async unlinkFixedPartner(uid: string, player: Player): Promise<void> {
    const now = this.now();
    this.mutateInscriptions(uid, (docs) => {
      for (const id of [player.docId, player.fixedPartnerId]) {
        if (id && docs[id]) docs[id] = { ...docs[id], fixedPartnerId: null, fixedPartnerName: null, updatedAt: now };
      }
    });
  }

  async markNotified(uid: string, docIds: string[]): Promise<void> {
    if (docIds.length === 0) return;
    const now = this.now();
    this.mutateInscriptions(uid, (docs) => {
      for (const id of docIds) if (docs[id]) docs[id] = { ...docs[id], confirmedNotified: true, updatedAt: now };
    });
  }

  async removeInscription(uid: string, player: Player): Promise<void> {
    const now = this.now();
    this.mutateInscriptions(uid, (docs) => {
      const partnerId = player.fixedPartnerId;
      if (partnerId && docs[partnerId]) docs[partnerId] = { ...docs[partnerId], fixedPartnerId: null, fixedPartnerName: null, updatedAt: now };
      delete docs[player.docId];
    });
  }

  async clearAllInscriptions(uid: string, players: Player[]): Promise<void> {
    this.mutateInscriptions(uid, (docs) => {
      for (const p of players) delete docs[p.docId];
    });
  }

  // ── Winners ──
  observeWinners(uid: string, next: Listener<Winner[]>, _e: ErrorListener): Unsubscribe {
    const key = this.key(uid, 'winners');
    return this.observe(
      key,
      () => Object.values(this.docs<Winner>(uid, 'winners')).sort((a, b) => (b.createdAt ?? 0) - (a.createdAt ?? 0)),
      next
    );
  }

  async addWinner(uid: string, input: WinnerInput): Promise<void> {
    const clean = sanitizeWinner(input);
    const docs = this.docs<Winner>(uid, 'winners');
    const id = newId();
    const now = this.now();
    docs[id] = { docId: id, userId: uid, ...clean, imageUri: clean.imageUri ?? null, createdAt: now, updatedAt: now };
    this.write(this.key(uid, 'winners'), docs);
  }

  async removeWinner(uid: string, docId: string): Promise<void> {
    const docs = this.docs<Winner>(uid, 'winners');
    delete docs[docId];
    this.write(this.key(uid, 'winners'), docs);
  }

  async clearWinners(uid: string, winners: Winner[]): Promise<void> {
    const docs = this.docs<Winner>(uid, 'winners');
    for (const w of winners) delete docs[w.docId];
    this.write(this.key(uid, 'winners'), docs);
  }

  // ── Bot messages ──
  observeBotMessages(uid: string, next: Listener<BotChatMessage[]>, _e: ErrorListener): Unsubscribe {
    const key = this.key(uid, 'bot_messages');
    return this.observe(
      key,
      () => Object.values(this.docs<BotChatMessage>(uid, 'bot_messages')).sort((a, b) => (a.createdAt ?? 0) - (b.createdAt ?? 0)),
      next
    );
  }

  async addBotMessage(uid: string, input: BotMessageInput): Promise<void> {
    const clean = sanitizeBotMessage(input);
    const docs = this.docs<BotChatMessage>(uid, 'bot_messages');
    const id = newId();
    const now = this.now();
    docs[id] = { docId: id, userId: uid, ...clean, createdAt: now, updatedAt: now };
    this.write(this.key(uid, 'bot_messages'), docs);
  }

  async clearBotMessages(uid: string, messages: BotChatMessage[]): Promise<void> {
    const docs = this.docs<BotChatMessage>(uid, 'bot_messages');
    for (const m of messages) delete docs[m.docId];
    this.write(this.key(uid, 'bot_messages'), docs);
  }
}
