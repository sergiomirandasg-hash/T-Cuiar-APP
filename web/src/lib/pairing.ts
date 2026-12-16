// Pair & court draw logic ported from PadelViewModel.kt
// (generatePairings, shuffleCourts, swapPlayers, getAssignedCourtMap,
// syncPairObjectsWithLatestPlayers). Pure functions so they can be tested.

import { MAX_CONFIRMED, type Player, type PlayerPair } from './types';

export const DEFAULT_MASC_COURTS = [1, 2, 3, 4];
export const DEFAULT_MIXED_COURTS = [5, 6, 7, 8];
const PAIRS_PER_GROUP = 8; // 4 courts × 2 pairs

export interface DrawState {
  /** Courts 5-8 (first 8 pairs play, the rest wait). */
  mixedPairs: PlayerPair[];
  mixedExtra: Player | null;
  /** Courts 1-4 (first 8 pairs play, the rest wait). */
  masculinePairs: PlayerPair[];
  masculineExtra: Player | null;
  masculineCourtNumbers: number[];
  mixedCourtNumbers: number[];
  fixedPairIds: Set<string>;
  hasCompletedDraw: boolean;
}

export type Rng = () => number;

export function emptyDraw(): DrawState {
  return {
    mixedPairs: [],
    mixedExtra: null,
    masculinePairs: [],
    masculineExtra: null,
    masculineCourtNumbers: [...DEFAULT_MASC_COURTS],
    mixedCourtNumbers: [...DEFAULT_MIXED_COURTS],
    fixedPairIds: new Set(),
    hasCompletedDraw: false,
  };
}

export function shuffled<T>(list: readonly T[], rng: Rng = Math.random): T[] {
  const out = [...list];
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(rng() * (i + 1));
    [out[i], out[j]] = [out[j], out[i]];
  }
  return out;
}

/** Players that form a valid, mutual pre-fixed pair inside the Top 32. */
export function computeFixedPairIds(players: Player[]): Set<string> {
  const active = players.slice(0, MAX_CONFIRMED);
  const byId = new Map(players.map((p) => [p.docId, p]));
  const activeIds = new Set(active.map((p) => p.docId));
  const ids = new Set<string>();
  for (const p of active) {
    const partnerId = p.fixedPartnerId;
    if (!partnerId) continue;
    const partner = byId.get(partnerId);
    if (partner && activeIds.has(partner.docId) && partner.fixedPartnerId === p.docId) {
      ids.add(p.docId);
      ids.add(partner.docId);
    }
  }
  return ids;
}

/** Distinct pre-fixed pairs among the Top 32 (as shown in the Duplas tab). */
export function preFixedPairs(players: Player[]): PlayerPair[] {
  const active = players.slice(0, MAX_CONFIRMED);
  const byId = new Map(active.map((p) => [p.docId, p]));
  const seen = new Set<string>();
  const out: PlayerPair[] = [];
  for (const p of active) {
    if (seen.has(p.docId) || !p.fixedPartnerId) continue;
    const partner = byId.get(p.fixedPartnerId);
    if (partner && partner.fixedPartnerId === p.docId && !seen.has(partner.docId)) {
      seen.add(p.docId);
      seen.add(partner.docId);
      out.push([p, partner]);
    }
  }
  return out;
}

/**
 * Builds pairs for the Top 32 players: pre-fixed pairs are kept together,
 * then random mixed (M+F) pairs go to courts 5-8 and same-gender pairs to
 * courts 1-4, overflowing between the two groups when one has empty slots.
 */
export function generatePairings(
  playersList: Player[],
  previous: DrawState,
  markAsDrawn = true,
  rng: Rng = Math.random
): DrawState {
  const activePlayers = playersList.slice(0, MAX_CONFIRMED);
  if (activePlayers.length === 0) return emptyDraw();

  const byId = new Map(activePlayers.map((p) => [p.docId, p]));
  const fixedIds = new Set<string>();
  const fixedMixed: PlayerPair[] = [];
  const fixedMasc: PlayerPair[] = [];
  const fixedFem: PlayerPair[] = [];

  for (const player of activePlayers) {
    if (fixedIds.has(player.docId) || !player.fixedPartnerId) continue;
    const partner = byId.get(player.fixedPartnerId);
    if (!partner || fixedIds.has(partner.docId) || partner.fixedPartnerId !== player.docId) continue;
    fixedIds.add(player.docId);
    fixedIds.add(partner.docId);
    if (player.category !== partner.category) {
      fixedMixed.push(player.category === 'Masculino' ? [player, partner] : [partner, player]);
    } else if (player.category === 'Masculino') {
      fixedMasc.push([player, partner]);
    } else {
      fixedFem.push([player, partner]);
    }
  }

  const remaining = activePlayers.filter((p) => !fixedIds.has(p.docId));
  const females = shuffled(remaining.filter((p) => p.category === 'Feminino'), rng);
  const males = shuffled(remaining.filter((p) => p.category === 'Masculino'), rng);

  // Mixed pairs: fixed mixed first, then random M+F.
  const mixedList: PlayerPair[] = [...fixedMixed];
  const randomMixedCount = Math.min(females.length, males.length);
  for (let i = 0; i < randomMixedCount; i++) mixedList.push([males.shift()!, females.shift()!]);

  // Same-gender pools: fixed first, then random.
  const mascPool: PlayerPair[] = [...fixedMasc];
  while (males.length >= 2) mascPool.push([males.shift()!, males.shift()!]);
  const femPool: PlayerPair[] = [...fixedFem];
  while (females.length >= 2) femPool.push([females.shift()!, females.shift()!]);

  const leftovers = [...females, ...males];

  // Courts 5-8 (Misto draw: max 8 playing pairs).
  const activeMisto: PlayerPair[] = [];
  const waitingMisto: PlayerPair[] = [];
  if (mixedList.length >= PAIRS_PER_GROUP) {
    activeMisto.push(...mixedList.slice(0, PAIRS_PER_GROUP));
    waitingMisto.push(...mixedList.slice(PAIRS_PER_GROUP));
  } else {
    activeMisto.push(...mixedList);
    // Female pairs play on courts 5-8 when there's room.
    while (activeMisto.length < PAIRS_PER_GROUP && femPool.length > 0) activeMisto.push(femPool.shift()!);
    // Male pairs only move here when courts 1-4 would overflow.
    while (activeMisto.length < PAIRS_PER_GROUP && mascPool.length > PAIRS_PER_GROUP) activeMisto.push(mascPool.pop()!);
  }

  // Courts 1-4 (Masculino draw: max 8 playing pairs).
  const mascDraw: PlayerPair[] = [...mascPool, ...femPool];
  while (mascDraw.length < PAIRS_PER_GROUP && waitingMisto.length > 0) mascDraw.push(waitingMisto.shift()!);
  while (activeMisto.length < PAIRS_PER_GROUP && mascDraw.length > PAIRS_PER_GROUP) activeMisto.push(mascDraw.pop()!);

  return {
    mixedPairs: [...activeMisto, ...waitingMisto],
    masculinePairs: mascDraw,
    mixedExtra: leftovers[0] ?? null,
    masculineExtra: leftovers[1] ?? null,
    masculineCourtNumbers: [...DEFAULT_MASC_COURTS],
    mixedCourtNumbers: [...DEFAULT_MIXED_COURTS],
    fixedPairIds: fixedIds,
    hasCompletedDraw: markAsDrawn ? true : previous.hasCompletedDraw,
  };
}

/** "Sortear Campos": shuffles which playing pairs meet on which court. */
export function shuffleCourts(state: DrawState, players: Player[], rng: Rng = Math.random): DrawState {
  if (players.length === 0) return state;
  let base = state;
  if (base.masculinePairs.length === 0 && base.mixedPairs.length === 0) {
    base = generatePairings(players, base, true, rng);
  }
  return {
    ...base,
    masculinePairs: [
      ...shuffled(base.masculinePairs.slice(0, PAIRS_PER_GROUP), rng),
      ...base.masculinePairs.slice(PAIRS_PER_GROUP),
    ],
    masculineCourtNumbers: shuffled(DEFAULT_MASC_COURTS, rng),
    mixedPairs: [
      ...shuffled(base.mixedPairs.slice(0, PAIRS_PER_GROUP), rng),
      ...base.mixedPairs.slice(PAIRS_PER_GROUP),
    ],
    mixedCourtNumbers: shuffled(DEFAULT_MIXED_COURTS, rng),
    hasCompletedDraw: true,
  };
}

type Slot =
  | { kind: 'masc'; index: number; first: boolean }
  | { kind: 'mascExtra' }
  | { kind: 'mixed'; index: number; first: boolean }
  | { kind: 'mixedExtra' }
  | null;

function locate(state: DrawState, id: string): Slot {
  const mi = state.masculinePairs.findIndex(([a, b]) => a.docId === id || b.docId === id);
  if (mi !== -1) return { kind: 'masc', index: mi, first: state.masculinePairs[mi][0].docId === id };
  if (state.masculineExtra?.docId === id) return { kind: 'mascExtra' };
  const xi = state.mixedPairs.findIndex(([a, b]) => a.docId === id || b.docId === id);
  if (xi !== -1) return { kind: 'mixed', index: xi, first: state.mixedPairs[xi][0].docId === id };
  if (state.mixedExtra?.docId === id) return { kind: 'mixedExtra' };
  return null;
}

/** Manual swap of two players anywhere in the draw (admin tap-to-swap). */
export function swapPlayers(state: DrawState, p1: Player, p2: Player): DrawState {
  const masc = state.masculinePairs.map((p) => [...p] as PlayerPair);
  const mixed = state.mixedPairs.map((p) => [...p] as PlayerPair);
  let mascExtra = state.masculineExtra;
  let mixedExtra = state.mixedExtra;
  const slot1 = locate(state, p1.docId);
  const slot2 = locate(state, p2.docId);

  const place = (slot: Slot, player: Player) => {
    if (!slot) return;
    switch (slot.kind) {
      case 'masc': masc[slot.index][slot.first ? 0 : 1] = player; break;
      case 'mascExtra': mascExtra = player; break;
      case 'mixed': mixed[slot.index][slot.first ? 0 : 1] = player; break;
      case 'mixedExtra': mixedExtra = player; break;
    }
  };
  place(slot1, p2);
  place(slot2, p1);
  return { ...state, masculinePairs: masc, masculineExtra: mascExtra, mixedPairs: mixed, mixedExtra };
}

/** docId → court number for every player currently on a court. */
export function getAssignedCourtMap(state: DrawState): Map<string, number> {
  const map = new Map<string, number>();
  state.masculinePairs.slice(0, PAIRS_PER_GROUP).forEach(([a, b], idx) => {
    const court = state.masculineCourtNumbers[Math.floor(idx / 2)] ?? Math.floor(idx / 2) + 1;
    map.set(a.docId, court);
    map.set(b.docId, court);
  });
  state.mixedPairs.slice(0, PAIRS_PER_GROUP).forEach(([a, b], idx) => {
    const court = state.mixedCourtNumbers[Math.floor(idx / 2)] ?? Math.floor(idx / 2) + 5;
    map.set(a.docId, court);
    map.set(b.docId, court);
  });
  return map;
}

/** The two pairs playing on a given court number (1-8). */
export function pairsForCourt(state: DrawState, courtNum: number): [PlayerPair | undefined, PlayerPair | undefined] {
  const isMasc = courtNum <= 4;
  const courts = isMasc ? state.masculineCourtNumbers : state.mixedCourtNumbers;
  const pairs = isMasc ? state.masculinePairs : state.mixedPairs;
  const fallback = isMasc ? courtNum - 1 : courtNum - 5;
  const found = courts.indexOf(courtNum);
  const slot = found === -1 ? fallback : found;
  return [pairs[slot * 2], pairs[slot * 2 + 1]];
}

function drawIds(state: DrawState): Set<string> {
  const ids = new Set<string>();
  for (const [a, b] of [...state.mixedPairs, ...state.masculinePairs]) {
    ids.add(a.docId);
    ids.add(b.docId);
  }
  if (state.mixedExtra) ids.add(state.mixedExtra.docId);
  if (state.masculineExtra) ids.add(state.masculineExtra.docId);
  return ids;
}

function sameSet(a: Set<string>, b: Set<string>): boolean {
  if (a.size !== b.size) return false;
  for (const v of a) if (!b.has(v)) return false;
  return true;
}

/**
 * Called on every inscriptions snapshot: regenerates the draw when the Top 32
 * changed, otherwise refreshes player objects (names, partners) in place.
 */
export function syncDrawWithPlayers(state: DrawState, players: Player[], rng: Rng = Math.random): DrawState {
  if (players.length === 0) return emptyDraw();
  if (state.mixedPairs.length === 0 && state.masculinePairs.length === 0) {
    return generatePairings(players, state, false, rng);
  }
  const activeIds = new Set(players.slice(0, MAX_CONFIRMED).map((p) => p.docId));
  if (!sameSet(drawIds(state), activeIds)) {
    return generatePairings(players, state, state.hasCompletedDraw, rng);
  }
  const byId = new Map(players.map((p) => [p.docId, p]));
  const refresh = (pairs: PlayerPair[]) =>
    pairs.flatMap(([a, b]) => {
      const na = byId.get(a.docId);
      const nb = byId.get(b.docId);
      return na && nb ? [[na, nb] as PlayerPair] : [];
    });
  return {
    ...state,
    fixedPairIds: computeFixedPairIds(players),
    mixedPairs: refresh(state.mixedPairs),
    masculinePairs: refresh(state.masculinePairs),
    mixedExtra: state.mixedExtra ? byId.get(state.mixedExtra.docId) ?? null : null,
    masculineExtra: state.masculineExtra ? byId.get(state.masculineExtra.docId) ?? null : null,
  };
}

// ── Persistence (device-local) ───────────────────────────────────────
// The Android app keeps the draw in memory only; on the web a page refresh
// is common, so the draw is saved per user in localStorage as player ids.

export interface SerializedDraw {
  mixedPairs: [string, string][];
  masculinePairs: [string, string][];
  mixedExtra: string | null;
  masculineExtra: string | null;
  masculineCourtNumbers: number[];
  mixedCourtNumbers: number[];
  hasCompletedDraw: boolean;
}

export function serializeDraw(state: DrawState): SerializedDraw {
  const ids = (pairs: PlayerPair[]) => pairs.map(([a, b]) => [a.docId, b.docId] as [string, string]);
  return {
    mixedPairs: ids(state.mixedPairs),
    masculinePairs: ids(state.masculinePairs),
    mixedExtra: state.mixedExtra?.docId ?? null,
    masculineExtra: state.masculineExtra?.docId ?? null,
    masculineCourtNumbers: state.masculineCourtNumbers,
    mixedCourtNumbers: state.mixedCourtNumbers,
    hasCompletedDraw: state.hasCompletedDraw,
  };
}

/** Rebuilds a saved draw; returns null if it no longer matches the players. */
export function restoreDraw(saved: SerializedDraw, players: Player[]): DrawState | null {
  const byId = new Map(players.map((p) => [p.docId, p]));
  const pairs = (list: [string, string][]): PlayerPair[] | null => {
    const out: PlayerPair[] = [];
    for (const [a, b] of list) {
      const pa = byId.get(a);
      const pb = byId.get(b);
      if (!pa || !pb) return null;
      out.push([pa, pb]);
    }
    return out;
  };
  const mixed = pairs(saved.mixedPairs ?? []);
  const masc = pairs(saved.masculinePairs ?? []);
  if (!mixed || !masc) return null;
  const restored: DrawState = {
    mixedPairs: mixed,
    masculinePairs: masc,
    mixedExtra: saved.mixedExtra ? byId.get(saved.mixedExtra) ?? null : null,
    masculineExtra: saved.masculineExtra ? byId.get(saved.masculineExtra) ?? null : null,
    masculineCourtNumbers: saved.masculineCourtNumbers?.length === 4 ? saved.masculineCourtNumbers : [...DEFAULT_MASC_COURTS],
    mixedCourtNumbers: saved.mixedCourtNumbers?.length === 4 ? saved.mixedCourtNumbers : [...DEFAULT_MIXED_COURTS],
    fixedPairIds: computeFixedPairIds(players),
    hasCompletedDraw: !!saved.hasCompletedDraw,
  };
  const activeIds = new Set(players.slice(0, MAX_CONFIRMED).map((p) => p.docId));
  return sameSet(drawIds(restored), activeIds) ? restored : null;
}
