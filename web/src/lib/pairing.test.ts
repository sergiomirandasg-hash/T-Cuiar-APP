import { describe, expect, it } from 'vitest';
import {
  emptyDraw, generatePairings, getAssignedCourtMap, pairsForCourt, restoreDraw, serializeDraw,
  shuffleCourts, swapPlayers, syncDrawWithPlayers,
} from './pairing';
import type { Category, Player } from './types';

let seq = 0;
function player(name: string, category: Category, extra: Partial<Player> = {}): Player {
  seq++;
  return { docId: extra.docId ?? `p${seq}`, userId: 'u', name, category, inscribedAtMs: seq, confirmedNotified: false, ...extra };
}
function roster(m: number, f: number): Player[] {
  return [
    ...Array.from({ length: m }, (_, i) => player(`M${i}`, 'Masculino')),
    ...Array.from({ length: f }, (_, i) => player(`F${i}`, 'Feminino')),
  ];
}
const ids = (s: ReturnType<typeof generatePairings>) =>
  [...s.masculinePairs, ...s.mixedPairs].flat().map((p) => p.docId).concat(
    [s.mixedExtra, s.masculineExtra].filter(Boolean).map((p) => p!.docId)
  );

describe('generatePairings', () => {
  it('places everyone in the Top 32 exactly once and ignores reserves', () => {
    const players = roster(18, 17); // 35 like "Simular 35 Jogadores"
    const s = generatePairings(players, emptyDraw());
    const all = ids(s);
    expect(new Set(all).size).toBe(all.length);
    expect(all.length).toBe(32);
    expect(new Set(all)).toEqual(new Set(players.slice(0, 32).map((p) => p.docId)));
    expect(s.hasCompletedDraw).toBe(true);
  });

  it('builds mixed pairs (M+F) for courts 5-8', () => {
    const s = generatePairings(roster(8, 8), emptyDraw());
    expect(s.mixedPairs).toHaveLength(8);
    for (const [a, b] of s.mixedPairs) {
      expect(a.category).toBe('Masculino');
      expect(b.category).toBe('Feminino');
    }
  });

  it('keeps pre-fixed partners together', () => {
    const a = player('Ana', 'Feminino', { docId: 'a', fixedPartnerId: 'b' });
    const b = player('Bia', 'Feminino', { docId: 'b', fixedPartnerId: 'a' });
    const players = [a, b, ...roster(6, 2)];
    for (let i = 0; i < 20; i++) {
      const s = generatePairings(players, emptyDraw());
      const pair = [...s.mixedPairs, ...s.masculinePairs].find(([x, y]) => x.docId === 'a' || y.docId === 'a')!;
      expect(new Set(pair.map((p) => p.docId))).toEqual(new Set(['a', 'b']));
      expect(s.fixedPairIds).toEqual(new Set(['a', 'b']));
    }
  });

  it('does not empty courts 1-4 when there are few mixed pairs', () => {
    const s = generatePairings(roster(15, 3), emptyDraw());
    // 3 mixed pairs + 6 male pairs: male pairs stay on courts 1-4
    expect(s.mixedPairs).toHaveLength(3);
    expect(s.masculinePairs).toHaveLength(6);
  });

  it('overflows extra same-gender pairs into empty mixed courts', () => {
    const s = generatePairings(roster(32, 0), emptyDraw());
    expect(s.masculinePairs).toHaveLength(8);
    expect(s.mixedPairs).toHaveLength(8);
  });

  it('reports leftover single players as extras', () => {
    const s = generatePairings(roster(3, 0), emptyDraw());
    expect(s.masculinePairs).toHaveLength(1);
    expect(s.mixedExtra).not.toBeNull();
  });

  it('does not mark as drawn when asked not to', () => {
    expect(generatePairings(roster(4, 4), emptyDraw(), false).hasCompletedDraw).toBe(false);
  });
});

describe('courts & swaps', () => {
  it('maps players to courts 1-8', () => {
    const s = generatePairings(roster(16, 16), emptyDraw());
    const map = getAssignedCourtMap(s);
    expect(map.size).toBe(32);
    expect(new Set(map.values())).toEqual(new Set([1, 2, 3, 4, 5, 6, 7, 8]));
    const [pa, pb] = pairsForCourt(s, 6);
    expect(map.get(pa![0].docId)).toBe(6);
    expect(map.get(pb![1].docId)).toBe(6);
  });

  it('shuffleCourts keeps the same pairs', () => {
    const s = generatePairings(roster(16, 16), emptyDraw(), false);
    const shuffled = shuffleCourts(s, roster(0, 0).concat(s.masculinePairs.flat()));
    const key = (pairs: typeof s.mixedPairs) => pairs.map((p) => p.map((x) => x.docId).sort().join('+')).sort();
    expect(key(shuffled.mixedPairs)).toEqual(key(s.mixedPairs));
    expect(key(shuffled.masculinePairs)).toEqual(key(s.masculinePairs));
    expect(shuffled.hasCompletedDraw).toBe(true);
  });

  it('swapPlayers exchanges two players between courts', () => {
    const s = generatePairings(roster(8, 8), emptyDraw());
    const p1 = s.mixedPairs[0][0];
    const p2 = s.mixedPairs[3][1];
    const out = swapPlayers(s, p1, p2);
    expect(out.mixedPairs[0][0].docId).toBe(p2.docId);
    expect(out.mixedPairs[3][1].docId).toBe(p1.docId);
  });
});

describe('sync & persistence', () => {
  it('keeps the draw when players only change details', () => {
    const players = roster(8, 8);
    const s = generatePairings(players, emptyDraw());
    const renamed = players.map((p) => ({ ...p, name: p.name + '!' }));
    const synced = syncDrawWithPlayers(s, renamed);
    expect(synced.mixedPairs.map((p) => p[0].docId)).toEqual(s.mixedPairs.map((p) => p[0].docId));
    expect(synced.mixedPairs[0][0].name.endsWith('!')).toBe(true);
  });

  it('regenerates when the Top 32 changes', () => {
    const players = roster(4, 4);
    const s = generatePairings(players, emptyDraw());
    const synced = syncDrawWithPlayers(s, [...players, player('Novo', 'Masculino'), player('Nova', 'Feminino')]);
    expect(ids(synced)).toHaveLength(10);
    expect(synced.hasCompletedDraw).toBe(true);
  });

  it('round-trips through serialize/restore', () => {
    const players = roster(10, 9);
    const s = shuffleCourts(generatePairings(players, emptyDraw()), players);
    const restored = restoreDraw(JSON.parse(JSON.stringify(serializeDraw(s))), players)!;
    expect(serializeDraw(restored)).toEqual(serializeDraw(s));
    expect(restoreDraw(serializeDraw(s), players.slice(1))).toBeNull();
  });
});
