// Offline WhatsApp bot ("Modo Local"): a rule-based stand-in for the Gemini
// engine. It understands the same intents — add players (single sentence or
// a pasted WhatsApp list), check a player's status, and build the list.

import { MAX_CONFIRMED, type Category, type Player } from '../lib/types';
import { buildFullInscriptionsWhatsAppList, buildPlayerStatusMessage } from '../lib/whatsapp';
import type { BotContext, BotDecision, BotEngine, ParsedBotPlayer } from './botTypes';

export function fold(s: string): string {
  return s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
}

const ADD_VERBS = /\b(inscreve|inscreva|inscrever|inscrevam|adiciona|adicionar|acrescenta|extrai|regista|registar|mete|coloca|junta)\b/;
const LIST_REQUEST = /\blista\b/;
const LIST_VERBS = /\b(cria|criar|gera|gerar|formata|envia|enviar|mostra|partilha|atualiza|atualizada)\b/;
const CONFIRMED_QUERY = /\b(quais|quem|verifica|informa)\b.*\bconfirmad/;
const STATUS_QUERY = /\b(joga|jogo|confirmad[oa]s?|vaga|inscrit[oa]|reserva|suplente|estou|esta na lista)\b/;

const FEMALE_NAMES = new Set([
  'ines', 'beatriz', 'raquel', 'isabel', 'carmen', 'ester', 'esther', 'ruth', 'lurdes', 'merces', 'conceicao',
  'assuncao', 'luz', 'yasmin', 'jasmin', 'elizabeth', 'ingrid', 'miriam', 'carol', 'michele', 'nicole', 'rachel',
  'leonor', 'filomena', 'judite', 'madalena', 'irene', 'denise', 'janet', 'rosemary', 'aline', 'eliane',
]);
const MALE_ENDING_IN_A = new Set(['luca', 'joshua', 'nikita', 'mustafa', 'elia', 'jonatha', 'garcia', 'costa', 'kiala']);

/** Best-effort gender guess for Portuguese first names. */
export function guessCategory(fullName: string): Category {
  const first = fold(fullName.trim().split(/\s+/)[0] ?? '');
  if (FEMALE_NAMES.has(first)) return 'Feminino';
  if (first.endsWith('a') && !MALE_ENDING_IN_A.has(first)) return 'Feminino';
  return 'Masculino';
}

function titleCase(name: string): string {
  const lower = new Set(['de', 'da', 'do', 'das', 'dos', 'e']);
  return name
    .split(' ')
    .map((w, i) => (i > 0 && lower.has(w.toLowerCase()) ? w.toLowerCase() : w.charAt(0).toUpperCase() + w.slice(1)))
    .join(' ');
}

const HEADER_WORDS = /\b(lista|sabado|confirmad|suplente|reserva|missa|padel|team|concentracao|jogos|inscric|campo|horario)\b/;

/** Parses one segment ("2. Ana Costa (F) 923 111 222") into a player. */
export function parsePlayerSegment(segment: string): ParsedBotPlayer | null {
  let s = segment.trim();
  if (!s) return null;
  const folded = fold(s);
  if (s.endsWith(':') || HEADER_WORDS.test(folded)) return null;

  let category: Category | null = null;
  if (/\((f|fem|feminino)\)|♀|\s-\s?f$|\sf$/i.test(s)) category = 'Feminino';
  else if (/\((m|masc|masculino)\)|♂|\s-\s?m$|\sm$/i.test(s)) category = 'Masculino';

  const phoneMatch = s.match(/(\+?\d[\d\s-]{6,}\d)/);
  const phone = phoneMatch ? phoneMatch[1].replace(/[^\d+]/g, '') : null;
  if (phoneMatch) s = s.replace(phoneMatch[1], ' ');

  s = s
    .replace(/^\s*(r\d+|\d+)\s*[.)\-:ºª]?\s*/i, '') // list numbering: "1.", "12)", "R3."
    .replace(/\((f|fem|feminino|m|masc|masculino)\)/gi, ' ')
    .replace(/[♀♂]/g, ' ')
    .replace(/\s-\s?[fm]$|\s[fm]$/i, ' ')
    .replace(/\(.*?\)/g, ' ')
    .replace(/[^\p{L}\s'.-]/gu, ' ') // emojis, symbols, digits
    .replace(/\s+/g, ' ')
    .trim();

  const article = s.match(/^(o|a)\s+/i);
  if (article) {
    if (!category) category = article[1].toLowerCase() === 'a' ? 'Feminino' : 'Masculino';
    s = s.slice(article[0].length);
  }
  s = s.replace(/^(e|eu|tambem|também)\s+/i, '').replace(/^[.\-'\s]+|[.\-'\s]+$/g, '');

  const words = s.split(' ').filter(Boolean);
  if (words.length === 0 || words.length > 6 || s.length < 2 || s.length > 60) return null;
  if (!/\p{L}{2,}/u.test(s)) return null;

  const name = titleCase(s);
  return { name, category: category ?? guessCategory(name), phone };
}

/** Extracts all players from an ADD request (sentence or pasted list). */
export function extractPlayers(message: string): ParsedBotPlayer[] {
  let body = message;
  const colon = body.indexOf(':\n');
  if (colon !== -1) body = body.slice(colon + 2);

  const lines = body.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const segments: string[] = [];
  for (const line of lines) {
    const withoutVerb = line.replace(
      /^(por favor,?\s*)?(podes\s+)?(inscreve|inscreva|inscrever|adiciona|adicionar|acrescenta|regista|registar|mete|coloca|junta)(-me)?\s+(também\s+)?/i,
      ''
    ).replace(/\s+(na|para a|à)\s+(lista|missa).*$/i, '').replace(/\s+para\s+(o\s+)?s[aá]bado.*$/i, '');
    segments.push(...withoutVerb.split(/\s*[,;+&]\s*|\s+e\s+(?=(?:o|a)\s|\p{Lu})/u));
  }

  const seen = new Set<string>();
  const out: ParsedBotPlayer[] = [];
  for (const seg of segments) {
    const p = parsePlayerSegment(seg);
    if (!p) continue;
    const key = fold(p.name);
    if (seen.has(key)) continue;
    seen.add(key);
    out.push(p);
  }
  return out;
}

function findPlayer(message: string, players: Player[], selfName: string | null): Player | 'ambiguous' | null {
  const m = fold(message);
  if (selfName && /\b(estou|minha|meu|eu)\b/.test(m)) {
    const self = players.find((p) => fold(p.name) === fold(selfName));
    if (self) return self;
  }
  const full = players.filter((p) => m.includes(fold(p.name)));
  if (full.length >= 1) return full.sort((a, b) => b.name.length - a.name.length)[0];
  const byFirst = players.filter((p) => {
    const first = fold(p.name.split(' ')[0]);
    return first.length > 2 && new RegExp(`\\b${first}\\b`).test(m);
  });
  if (byFirst.length === 1) return byFirst[0];
  if (byFirst.length > 1) return 'ambiguous';
  return null;
}

function guessQueriedName(message: string): string | null {
  const m = message.match(/\b(?:o|a)\s+(\p{Lu}[\p{L}]+(?:\s+\p{Lu}[\p{L}]+)*)/u)
    ?? message.match(/(\p{Lu}[\p{L}]+(?:\s+\p{Lu}[\p{L}]+)+)/u);
  return m ? m[1] : null;
}

export function decideLocally(ctx: BotContext): BotDecision {
  const { players, saturdayDate } = ctx;
  const m = fold(ctx.userMessage);
  const base: Pick<BotDecision, 'playersToAdd' | 'checkedPlayerName' | 'whatsappBroadcastText'> = {
    playersToAdd: [], checkedPlayerName: null, whatsappBroadcastText: null,
  };
  const confirmedCount = Math.min(players.length, MAX_CONFIRMED);
  const reserves = Math.max(players.length - MAX_CONFIRMED, 0);

  if (ADD_VERBS.test(m)) {
    const parsed = extractPlayers(ctx.userMessage);
    if (parsed.length === 0 && ctx.currentUserDisplayName && /\b(inscreve-me|inscrever-me|me inscreve|inscreva-me)\b/.test(m)) {
      parsed.push({ name: ctx.currentUserDisplayName, category: guessCategory(ctx.currentUserDisplayName), phone: null });
    }
    const existing = new Set(players.map((p) => fold(p.name.trim())));
    const fresh = parsed.filter((p) => !existing.has(fold(p.name)));
    if (parsed.length === 0) {
      return { ...base, actionType: 'NONE', reply: 'Não consegui identificar nomes na mensagem. Exemplo: "Inscreve o João Silva e a Ana Costa (F) 923111222".' };
    }
    const names = fresh.map((p) => `${p.name} ${p.category === 'Feminino' ? '♀' : '♂'}`).join(', ');
    const dupes = parsed.length - fresh.length;
    const closedNote = ctx.isInscriptionsOpen ? '' : '\n\nNota: as inscrições estão oficialmente FECHADAS (abrem às quintas às 15:00).';
    const reply = fresh.length > 0
      ? `Feito! ✅ Identifiquei ${fresh.length} jogador(es) novo(s): ${names}.${dupes > 0 ? ` (${dupes} já estava(m) na lista.)` : ''} Os primeiros 32 ficam confirmados e os restantes vão para a reserva.${closedNote}`
      : 'Todos os jogadores mencionados já estão na lista de sábado. 👍';
    return { ...base, actionType: 'ADD_PLAYERS', playersToAdd: fresh, reply };
  }

  if (LIST_REQUEST.test(m) && LIST_VERBS.test(m)) {
    return {
      ...base,
      actionType: 'GENERATE_LIST',
      reply: `Aqui está a lista oficial para ${saturdayDate}: ${confirmedCount}/32 confirmados${reserves ? ` e ${reserves} na reserva` : ''}. Pronta a enviar no grupo! 📲`,
      whatsappBroadcastText: buildFullInscriptionsWhatsAppList(players, saturdayDate),
    };
  }

  if (CONFIRMED_QUERY.test(m)) {
    const reply = players.length === 0
      ? 'Ainda não há jogadores inscritos para sábado.'
      : `Para ${saturdayDate} há ${confirmedCount}/32 jogadores CONFIRMADOS (Top 32)${reserves ? ` e ${reserves} na fila de reservas (R1–R${reserves})` : ' e ninguém na reserva'}. ${32 - confirmedCount > 0 ? `Ainda há ${32 - confirmedCount} vaga(s).` : 'Lista principal completa!'}`;
    return {
      ...base,
      actionType: 'BROADCAST_CONFIRMATIONS',
      reply,
      whatsappBroadcastText: buildFullInscriptionsWhatsAppList(players, saturdayDate),
    };
  }

  if (STATUS_QUERY.test(m)) {
    const found = findPlayer(ctx.userMessage, players, ctx.currentUserDisplayName);
    if (found === 'ambiguous') {
      return { ...base, actionType: 'NONE', reply: 'Há mais do que um jogador com esse nome. Indica o nome completo, por favor.' };
    }
    if (!found) {
      const name = guessQueriedName(ctx.userMessage) ?? ctx.currentUserDisplayName ?? 'Esse jogador';
      return {
        ...base,
        actionType: 'CHECK_STATUS',
        checkedPlayerName: name,
        reply: `❌ ${name} ainda não está inscrito(a) para ${saturdayDate}. Para inscrever escreve: "Inscreve ${name}".`,
      };
    }
    const idx = players.indexOf(found);
    const court = ctx.courtLookup.get(found.docId);
    const partner = found.fixedPartnerName ?? null;
    const reply = idx < MAX_CONFIRMED
      ? `✅ ${found.name} está CONFIRMADO(A) para ${saturdayDate} na vaga #${idx + 1}/32${court != null ? `, Campo ${court}` : ''}${partner ? `, dupla fixa com ${partner}` : ''}. Concentração às 10:15!`
      : `⏳ ${found.name} está na fila de reservas (R${idx - 31}) para ${saturdayDate}. Avisamos assim que abrir vaga.`;
    return {
      ...base,
      actionType: 'CHECK_STATUS',
      checkedPlayerName: found.name,
      reply,
      whatsappBroadcastText: buildPlayerStatusMessage(found, idx, court, partner, saturdayDate),
    };
  }

  // A pasted list without instructions: treat multi-line names as inscriptions.
  if (ctx.userMessage.includes('\n')) {
    const parsed = extractPlayers(ctx.userMessage);
    if (parsed.length >= 2) return decideLocally({ ...ctx, userMessage: `Inscreve:\n${ctx.userMessage}` });
  }

  return {
    ...base,
    actionType: 'NONE',
    reply:
      'Posso ajudar com:\n• Inscrever jogadores — "Inscreve o Carlos Lima e a Ana Costa (F)"\n• Colar uma lista do WhatsApp\n• Ver se alguém está confirmado — "O Ivan joga sábado?"\n• Criar a lista oficial — "Cria a lista do WhatsApp"',
  };
}

export class LocalBotEngine implements BotEngine {
  readonly label = 'Assistente offline';
  async processMessage(ctx: BotContext): Promise<BotDecision> {
    await new Promise((r) => setTimeout(r, 350)); // feels like a chat reply
    return decideLocally(ctx);
  }
}
