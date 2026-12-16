import { describe, expect, it } from 'vitest';
import type { Player } from '../lib/types';
import { decideLocally, extractPlayers, guessCategory } from './localBot';
import { parseDecision } from './botTypes';

const ctx = (userMessage: string, players: Player[] = []) => ({
  userMessage, players, currentUserDisplayName: 'Sérgio Miranda', saturdayDate: 'Sábado, 19 de Dezembro',
  isInscriptionsOpen: true, courtLookup: new Map<string, number>(),
});
const mk = (name: string, i: number, category: Player['category'] = 'Masculino'): Player =>
  ({ docId: `d${i}`, userId: 'u', name, category, inscribedAtMs: i, confirmedNotified: false });

describe('local bot parser', () => {
  it('parses a sentence with articles, markers and phone', () => {
    const out = extractPlayers('Inscreve o João Silva e a Ana Costa (F) 923111222');
    expect(out).toEqual([
      { name: 'João Silva', category: 'Masculino', phone: null },
      { name: 'Ana Costa', category: 'Feminino', phone: '923111222' },
    ]);
  });

  it('parses a pasted WhatsApp list', () => {
    const out = extractPlayers(
      'Extrai e inscreve na lista de sábado todos estes jogadores da mensagem do WhatsApp:\n' +
      '✅ CONFIRMADOS (2/32):\n1. Ivan Silva 923200001\n2. Ana Costa (F)\n3) maria lopes ♀\n- Rui Santos - M'
    );
    expect(out.map((p) => [p.name, p.category, p.phone])).toEqual([
      ['Ivan Silva', 'Masculino', '923200001'],
      ['Ana Costa', 'Feminino', null],
      ['Maria Lopes', 'Feminino', null],
      ['Rui Santos', 'Masculino', null],
    ]);
  });

  it('guesses gender from Portuguese first names', () => {
    expect(guessCategory('Mariana Costa')).toBe('Feminino');
    expect(guessCategory('Inês Ramos')).toBe('Feminino');
    expect(guessCategory('Nelson Varela')).toBe('Masculino');
  });

  it('skips players already on the list', () => {
    const d = decideLocally(ctx('Inscreve Ivan Silva, Nuno Martins', [mk('Ivan Silva', 1)]));
    expect(d.actionType).toBe('ADD_PLAYERS');
    expect(d.playersToAdd.map((p) => p.name)).toEqual(['Nuno Martins']);
  });

  it('checks a player status', () => {
    const players = Array.from({ length: 34 }, (_, i) => mk(`Jogador${i} Teste`, i));
    players[2] = mk('Ivan Silva', 2);
    players[33] = mk('Ana Silva', 33, 'Feminino');
    const d1 = decideLocally(ctx('O Ivan joga sábado?', players));
    expect(d1.actionType).toBe('CHECK_STATUS');
    expect(d1.reply).toContain('#3/32');
    const d2 = decideLocally(ctx('A Ana Silva joga sábado?', players));
    expect(d2.reply).toContain('R2');
    const d3 = decideLocally(ctx('O Pedro Gomes joga sábado?', players));
    expect(d3.reply).toContain('Pedro Gomes ainda não está inscrito');
  });

  it('builds the WhatsApp list and confirmations summary', () => {
    const players = [mk('Ivan Silva', 1)];
    const list = decideLocally(ctx('Cria e formata a lista oficial de inscrições atualizada para enviar no grupo do WhatsApp.', players));
    expect(list.actionType).toBe('GENERATE_LIST');
    expect(list.whatsappBroadcastText).toContain('1. Ivan Silva ♂');
    const conf = decideLocally(ctx('Verifica e informa quais jogadores estão confirmados para os jogos de sábado (Top 32) e quem está na reserva.', players));
    expect(conf.actionType).toBe('BROADCAST_CONFIRMATIONS');
  });
});

describe('parseDecision (Gemini JSON)', () => {
  it('normalises the model output', () => {
    const d = parseDecision('```json\n{"reply":"Ok","actionType":"ADD_PLAYERS","playersToAdd":[{"name":" Ana ","category":"Feminino","phone":"null"},{"name":""}]}\n```');
    expect(d).toEqual({
      reply: 'Ok', actionType: 'ADD_PLAYERS', checkedPlayerName: null, whatsappBroadcastText: null,
      playersToAdd: [{ name: 'Ana', category: 'Feminino', phone: null }],
    });
  });
});
