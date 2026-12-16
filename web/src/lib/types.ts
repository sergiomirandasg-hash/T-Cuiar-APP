// Data models — mirror app/src/main/java/com/example/data/PadelModels.kt and
// the Firestore schema in firebase-blueprint.json, so the web app and the
// Android app can share the same database.

export type Category = 'Masculino' | 'Feminino';
export type Position = 'Direita' | 'Esquerda' | 'Ambos';
export type Level = 'Iniciante' | 'Intermédio' | 'Avançado';

export const CATEGORIES: Category[] = ['Masculino', 'Feminino'];
export const POSITIONS: Position[] = ['Direita', 'Esquerda', 'Ambos'];
export const LEVELS: Level[] = ['Iniciante', 'Intermédio', 'Avançado'];

export interface AthleteProfile {
  docId: string;
  userId: string;
  fullName: string;
  whatsappPhone: string;
  category: Category;
  position: Position;
  level: Level;
  email?: string | null;
  createdAt?: number | null;
  updatedAt?: number | null;
}

export interface Player {
  docId: string;
  userId: string;
  name: string;
  category: Category;
  whatsappPhone?: string | null;
  fixedPartnerId?: string | null;
  fixedPartnerName?: string | null;
  inscribedAtMs: number;
  confirmedNotified: boolean;
  createdAt?: number | null;
  updatedAt?: number | null;
}

export interface Winner {
  docId: string;
  userId: string;
  title: string;
  date: string;
  player1: string;
  player2: string;
  score: string;
  imageUri?: string | null;
  createdAt?: number | null;
  updatedAt?: number | null;
}

export interface BotChatMessage {
  docId: string;
  userId: string;
  sender: 'user' | 'bot';
  text: string;
  actionSummary?: string | null;
  whatsappBroadcastText?: string | null;
  createdAt?: number | null;
  updatedAt?: number | null;
}

export type PlayerPair = [Player, Player];

export type UiState<T> =
  | { status: 'loading' }
  | { status: 'success'; data: T }
  | { status: 'error'; message: string };

export const MAX_CONFIRMED = 32;

export function normalizeName(name: string): string {
  return name.trim().replace(/\s+/g, ' ');
}

export function asCategory(raw: unknown): Category {
  return raw === 'Feminino' ? 'Feminino' : 'Masculino';
}
