// Repository contract — mirrors FirestorePadelRepository.kt. Two
// implementations: Firestore (shared with the Android app) and localStorage.

import {
  CATEGORIES, LEVELS, POSITIONS, asCategory, normalizeName,
  type AthleteProfile, type BotChatMessage, type Category, type Level, type Player, type Position, type Winner,
} from '../lib/types';

export type Unsubscribe = () => void;
export type Listener<T> = (value: T) => void;
export type ErrorListener = (message: string) => void;

export interface ProfileInput {
  fullName: string;
  whatsappPhone: string;
  category: Category;
  position: Position;
  level: Level;
  email?: string | null;
}

export interface InscriptionInput {
  name: string;
  category: Category;
  whatsappPhone?: string | null;
}

export interface WinnerInput {
  title: string;
  date: string;
  player1: string;
  player2: string;
  score: string;
  imageUri?: string | null;
}

export interface BotMessageInput {
  sender: 'user' | 'bot';
  text: string;
  actionSummary?: string | null;
  whatsappBroadcastText?: string | null;
}

export interface PadelRepository {
  observeProfile(uid: string, next: Listener<AthleteProfile | null>, error: ErrorListener): Unsubscribe;
  saveProfile(uid: string, input: ProfileInput): Promise<void>;

  observeInscriptions(uid: string, next: Listener<Player[]>, error: ErrorListener): Unsubscribe;
  addInscription(uid: string, input: InscriptionInput): Promise<string>;
  addInscriptionsBatch(uid: string, entries: InscriptionInput[], baseTimestampMs?: number): Promise<number>;
  linkFixedPartner(uid: string, p1: Player, p2: Player, all: Player[]): Promise<void>;
  unlinkFixedPartner(uid: string, player: Player, all: Player[]): Promise<void>;
  markNotified(uid: string, docIds: string[]): Promise<void>;
  removeInscription(uid: string, player: Player, all: Player[]): Promise<void>;
  clearAllInscriptions(uid: string, players: Player[]): Promise<void>;

  observeWinners(uid: string, next: Listener<Winner[]>, error: ErrorListener): Unsubscribe;
  addWinner(uid: string, input: WinnerInput): Promise<void>;
  removeWinner(uid: string, docId: string): Promise<void>;
  clearWinners(uid: string, winners: Winner[]): Promise<void>;

  observeBotMessages(uid: string, next: Listener<BotChatMessage[]>, error: ErrorListener): Unsubscribe;
  addBotMessage(uid: string, input: BotMessageInput): Promise<void>;
  clearBotMessages(uid: string, messages: BotChatMessage[]): Promise<void>;
}

// ── Shared validation / sanitising (same limits as firestore.rules) ──

export function validateProfile(input: ProfileInput): ProfileInput {
  const fullName = normalizeName(input.fullName);
  const whatsappPhone = input.whatsappPhone.trim();
  if (fullName.length < 2 || fullName.length > 100) throw new Error('O nome deve ter entre 2 e 100 caracteres.');
  if (whatsappPhone.length < 6 || whatsappPhone.length > 30) throw new Error('Introduz um número de WhatsApp válido.');
  if (!CATEGORIES.includes(input.category)) throw new Error('Categoria inválida.');
  if (!POSITIONS.includes(input.position)) throw new Error('Posição inválida.');
  if (!LEVELS.includes(input.level)) throw new Error('Nível inválido.');
  const email = input.email?.trim() ? input.email.trim().slice(0, 150) : null;
  return { fullName, whatsappPhone, category: input.category, position: input.position, level: input.level, email };
}

export function sanitizeInscription(input: InscriptionInput): InscriptionInput | null {
  const name = normalizeName(input.name).slice(0, 100);
  if (!name) return null;
  const phone = input.whatsappPhone?.trim();
  return { name, category: asCategory(input.category), whatsappPhone: phone ? phone.slice(0, 30) : null };
}

export function sanitizeWinner(input: WinnerInput): WinnerInput {
  return {
    title: input.title.trim().slice(0, 120),
    date: input.date.trim().slice(0, 80),
    player1: input.player1.trim().slice(0, 100),
    player2: input.player2.trim().slice(0, 100),
    score: input.score.trim().slice(0, 40),
    imageUri: input.imageUri?.trim() ? input.imageUri.trim().slice(0, 500) : null,
  };
}

export function sanitizeBotMessage(input: BotMessageInput): BotMessageInput {
  const opt = (v: string | null | undefined, max: number) => (v?.trim() ? v.trim().slice(0, max) : null);
  return {
    sender: input.sender === 'user' ? 'user' : 'bot',
    text: input.text.trim().slice(0, 8000) || '…',
    actionSummary: opt(input.actionSummary, 500),
    whatsappBroadcastText: opt(input.whatsappBroadcastText, 8000),
  };
}

/** Drops null/undefined values (like Kotlin's `filterValues { it != null }`). */
export function compact<T extends Record<string, unknown>>(obj: T): Partial<T> {
  return Object.fromEntries(Object.entries(obj).filter(([, v]) => v !== null && v !== undefined)) as Partial<T>;
}
