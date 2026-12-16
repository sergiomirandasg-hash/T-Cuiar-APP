// Firestore backend — same collections, payloads and limits as
// FirestorePadelRepository.kt, so it satisfies ../../firestore.rules and
// shares data with the Android app:
//   users/{uid}                      athlete profile
//   users/{uid}/inscriptions/{id}    Saturday inscriptions
//   users/{uid}/winners/{id}         Hall of Fame
//   users/{uid}/bot_messages/{id}    WhatsApp bot chat history

import type { Auth } from 'firebase/auth';
import {
  collection, doc, getDoc, onSnapshot, orderBy, query, serverTimestamp, setDoc, updateDoc, writeBatch,
  Timestamp, type DocumentData, type Firestore, type QueryDocumentSnapshot,
} from 'firebase/firestore';
import { asCategory, type AthleteProfile, type BotChatMessage, type Player, type Winner } from '../lib/types';
import {
  compact, sanitizeBotMessage, sanitizeInscription, sanitizeWinner, validateProfile,
  type BotMessageInput, type ErrorListener, type InscriptionInput, type Listener,
  type PadelRepository, type ProfileInput, type Unsubscribe, type WinnerInput,
} from './repository';

type Op = 'create' | 'update' | 'delete' | 'list' | 'get' | 'write';

function millis(v: unknown): number | null {
  return v instanceof Timestamp ? v.toMillis() : typeof v === 'number' ? v : null;
}

const SNAP_OPTS = { serverTimestamps: 'estimate' } as const;

function toPlayer(s: QueryDocumentSnapshot<DocumentData>): Player {
  const d = s.data(SNAP_OPTS);
  return {
    docId: s.id,
    userId: d.userId ?? '',
    name: d.name ?? '',
    category: asCategory(d.category),
    whatsappPhone: d.whatsappPhone ?? null,
    fixedPartnerId: d.fixedPartnerId ?? null,
    fixedPartnerName: d.fixedPartnerName ?? null,
    inscribedAtMs: typeof d.inscribedAtMs === 'number' ? d.inscribedAtMs : 0,
    confirmedNotified: !!d.confirmedNotified,
    createdAt: millis(d.createdAt),
    updatedAt: millis(d.updatedAt),
  };
}

function toWinner(s: QueryDocumentSnapshot<DocumentData>): Winner {
  const d = s.data(SNAP_OPTS);
  return {
    docId: s.id, userId: d.userId ?? '', title: d.title ?? '', date: d.date ?? '',
    player1: d.player1 ?? '', player2: d.player2 ?? '', score: d.score ?? '',
    imageUri: d.imageUri ?? null, createdAt: millis(d.createdAt), updatedAt: millis(d.updatedAt),
  };
}

function toBotMessage(s: QueryDocumentSnapshot<DocumentData>): BotChatMessage {
  const d = s.data(SNAP_OPTS);
  return {
    docId: s.id, userId: d.userId ?? '', sender: d.sender === 'user' ? 'user' : 'bot', text: d.text ?? '',
    actionSummary: d.actionSummary ?? null, whatsappBroadcastText: d.whatsappBroadcastText ?? null,
    createdAt: millis(d.createdAt), updatedAt: millis(d.updatedAt),
  };
}

function chunk<T>(list: T[], size: number): T[][] {
  const out: T[][] = [];
  for (let i = 0; i < list.length; i += size) out.push(list.slice(i, i + size));
  return out;
}

export class FirestorePadelRepository implements PadelRepository {
  constructor(private db: Firestore, private auth: Auth) {}

  private requireUid(expected: string): string {
    const uid = this.auth.currentUser?.uid;
    if (!uid) throw new Error('Tens de iniciar sessão antes de aceder aos dados.');
    if (uid !== expected) throw new Error('O utilizador autenticado mudou; operação recusada.');
    return uid;
  }

  /** Structured error log, like FirestoreErrorHandler.kt. */
  private logError(error: unknown, operationType: Op, path: string): string {
    const user = this.auth.currentUser;
    const message = error instanceof Error ? error.message : String(error);
    console.error('Firestore Error:', JSON.stringify({
      error: message, operationType, path,
      authInfo: {
        userId: user?.uid ?? null, email: user?.email ?? null, emailVerified: user?.emailVerified ?? null,
        tenantId: user?.tenantId ?? null,
        providerInfo: user?.providerData.map((p) => ({ providerId: p.providerId, email: p.email })) ?? [],
      },
    }));
    return message;
  }

  private async run<T>(op: Op, path: string, fn: () => Promise<T>): Promise<T> {
    try {
      return await fn();
    } catch (e) {
      this.logError(e, op, path);
      throw e;
    }
  }

  private userDoc(uid: string) {
    return doc(this.db, 'users', uid);
  }

  private col(uid: string, name: 'inscriptions' | 'winners' | 'bot_messages') {
    return collection(this.db, 'users', uid, name);
  }

  // ── Profile ──
  observeProfile(uid: string, next: Listener<AthleteProfile | null>, error: ErrorListener): Unsubscribe {
    return onSnapshot(
      this.userDoc(uid),
      (snap) => {
        if (!snap.exists()) return next(null);
        const d = snap.data(SNAP_OPTS);
        next({
          docId: snap.id, userId: d.userId ?? uid, fullName: d.fullName ?? '', whatsappPhone: d.whatsappPhone ?? '',
          category: asCategory(d.category), position: d.position ?? 'Ambos', level: d.level ?? 'Intermédio',
          email: d.email ?? null, createdAt: millis(d.createdAt), updatedAt: millis(d.updatedAt),
        });
      },
      (e) => error(this.logError(e, 'get', `users/${uid}`))
    );
  }

  saveProfile(uid: string, input: ProfileInput): Promise<void> {
    return this.run('write', `users/${uid}`, async () => {
      this.requireUid(uid);
      const v = validateProfile(input);
      const ref = this.userDoc(uid);
      const exists = (await getDoc(ref)).exists();
      const fields = compact({
        fullName: v.fullName, whatsappPhone: v.whatsappPhone, category: v.category,
        position: v.position, level: v.level, email: v.email,
      });
      if (exists) {
        await updateDoc(ref, { ...fields, updatedAt: serverTimestamp() });
      } else {
        await setDoc(ref, { userId: uid, ...fields, createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
      }
    });
  }

  // ── Inscriptions ──
  observeInscriptions(uid: string, next: Listener<Player[]>, error: ErrorListener): Unsubscribe {
    return onSnapshot(
      query(this.col(uid, 'inscriptions'), orderBy('inscribedAtMs', 'asc')),
      (snap) => next(snap.docs.map(toPlayer)),
      (e) => error(this.logError(e, 'list', `users/${uid}/inscriptions`))
    );
  }

  private inscriptionPayload(uid: string, clean: InscriptionInput, inscribedAtMs: number) {
    return compact({
      userId: uid, name: clean.name, category: clean.category, whatsappPhone: clean.whatsappPhone,
      inscribedAtMs, confirmedNotified: false, createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    });
  }

  addInscription(uid: string, input: InscriptionInput): Promise<string> {
    return this.run('create', `users/${uid}/inscriptions`, async () => {
      this.requireUid(uid);
      const clean = sanitizeInscription(input);
      if (!clean) throw new Error('Por favor, introduz um nome válido.');
      const ref = doc(this.col(uid, 'inscriptions'));
      await setDoc(ref, this.inscriptionPayload(uid, clean, Date.now()));
      return ref.id;
    });
  }

  addInscriptionsBatch(uid: string, entries: InscriptionInput[], baseTimestampMs = Date.now()): Promise<number> {
    return this.run('write', `users/${uid}/inscriptions`, async () => {
      this.requireUid(uid);
      const valid = entries
        .map((e, idx) => ({ idx, clean: sanitizeInscription(e) }))
        .filter((e): e is { idx: number; clean: InscriptionInput } => e.clean !== null);
      let count = 0;
      for (const part of chunk(valid, 450)) {
        const batch = writeBatch(this.db);
        for (const { idx, clean } of part) {
          batch.set(doc(this.col(uid, 'inscriptions')), this.inscriptionPayload(uid, clean, baseTimestampMs + idx));
          count++;
        }
        await batch.commit();
      }
      return count;
    });
  }

  private clearPartner = { fixedPartnerId: null, fixedPartnerName: null };

  linkFixedPartner(uid: string, p1: Player, p2: Player, all: Player[]): Promise<void> {
    return this.run('update', `users/${uid}/inscriptions`, async () => {
      this.requireUid(uid);
      if (!p1.docId || !p2.docId || p1.docId === p2.docId) throw new Error('Jogadores inválidos para criar dupla.');
      const col = this.col(uid, 'inscriptions');
      const batch = writeBatch(this.db);
      const oldPartners = new Set([p1.fixedPartnerId, p2.fixedPartnerId].filter(
        (id): id is string => !!id && id !== p1.docId && id !== p2.docId
      ));
      for (const old of oldPartners) {
        if (all.some((p) => p.docId === old)) batch.update(doc(col, old), { ...this.clearPartner, updatedAt: serverTimestamp() });
      }
      batch.update(doc(col, p1.docId), { fixedPartnerId: p2.docId, fixedPartnerName: p2.name.slice(0, 100), updatedAt: serverTimestamp() });
      batch.update(doc(col, p2.docId), { fixedPartnerId: p1.docId, fixedPartnerName: p1.name.slice(0, 100), updatedAt: serverTimestamp() });
      await batch.commit();
    });
  }

  unlinkFixedPartner(uid: string, player: Player, all: Player[]): Promise<void> {
    return this.run('update', `users/${uid}/inscriptions/${player.docId}`, async () => {
      this.requireUid(uid);
      const col = this.col(uid, 'inscriptions');
      const batch = writeBatch(this.db);
      batch.update(doc(col, player.docId), { ...this.clearPartner, updatedAt: serverTimestamp() });
      const partnerId = player.fixedPartnerId;
      if (partnerId && all.some((p) => p.docId === partnerId)) {
        batch.update(doc(col, partnerId), { ...this.clearPartner, updatedAt: serverTimestamp() });
      }
      await batch.commit();
    });
  }

  markNotified(uid: string, docIds: string[]): Promise<void> {
    return this.run('update', `users/${uid}/inscriptions`, async () => {
      this.requireUid(uid);
      const ids = [...new Set(docIds.filter(Boolean))];
      if (ids.length === 0) return;
      const col = this.col(uid, 'inscriptions');
      for (const part of chunk(ids, 450)) {
        const batch = writeBatch(this.db);
        for (const id of part) batch.update(doc(col, id), { confirmedNotified: true, updatedAt: serverTimestamp() });
        await batch.commit();
      }
    });
  }

  removeInscription(uid: string, player: Player, all: Player[]): Promise<void> {
    return this.run('delete', `users/${uid}/inscriptions/${player.docId}`, async () => {
      this.requireUid(uid);
      const col = this.col(uid, 'inscriptions');
      const batch = writeBatch(this.db);
      const partnerId = player.fixedPartnerId;
      if (partnerId && all.some((p) => p.docId === partnerId)) {
        batch.update(doc(col, partnerId), { ...this.clearPartner, updatedAt: serverTimestamp() });
      }
      batch.delete(doc(col, player.docId));
      await batch.commit();
    });
  }

  private deleteAll(uid: string, name: 'inscriptions' | 'winners' | 'bot_messages', ids: string[]): Promise<void> {
    return this.run('delete', `users/${uid}/${name}`, async () => {
      this.requireUid(uid);
      const col = this.col(uid, name);
      for (const part of chunk(ids.filter(Boolean), 450)) {
        const batch = writeBatch(this.db);
        for (const id of part) batch.delete(doc(col, id));
        await batch.commit();
      }
    });
  }

  clearAllInscriptions(uid: string, players: Player[]): Promise<void> {
    return this.deleteAll(uid, 'inscriptions', players.map((p) => p.docId));
  }

  // ── Winners ──
  observeWinners(uid: string, next: Listener<Winner[]>, error: ErrorListener): Unsubscribe {
    return onSnapshot(
      query(this.col(uid, 'winners'), orderBy('createdAt', 'desc')),
      (snap) => next(snap.docs.map(toWinner)),
      (e) => error(this.logError(e, 'list', `users/${uid}/winners`))
    );
  }

  addWinner(uid: string, input: WinnerInput): Promise<void> {
    return this.run('create', `users/${uid}/winners`, async () => {
      this.requireUid(uid);
      const w = sanitizeWinner(input);
      await setDoc(doc(this.col(uid, 'winners')), compact({
        userId: uid, ...w, createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      }));
    });
  }

  removeWinner(uid: string, docId: string): Promise<void> {
    return this.deleteAll(uid, 'winners', [docId]);
  }

  clearWinners(uid: string, winners: Winner[]): Promise<void> {
    return this.deleteAll(uid, 'winners', winners.map((w) => w.docId));
  }

  // ── Bot messages ──
  observeBotMessages(uid: string, next: Listener<BotChatMessage[]>, error: ErrorListener): Unsubscribe {
    return onSnapshot(
      query(this.col(uid, 'bot_messages'), orderBy('createdAt', 'asc')),
      (snap) => next(snap.docs.map(toBotMessage)),
      (e) => error(this.logError(e, 'list', `users/${uid}/bot_messages`))
    );
  }

  addBotMessage(uid: string, input: BotMessageInput): Promise<void> {
    return this.run('create', `users/${uid}/bot_messages`, async () => {
      this.requireUid(uid);
      const m = sanitizeBotMessage(input);
      await setDoc(doc(this.col(uid, 'bot_messages')), compact({
        userId: uid, ...m, createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      }));
    });
  }

  clearBotMessages(uid: string, messages: BotChatMessage[]): Promise<void> {
    return this.deleteAll(uid, 'bot_messages', messages.map((m) => m.docId));
  }
}
