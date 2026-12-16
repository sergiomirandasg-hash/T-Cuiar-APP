import { MAX_CONFIRMED, type Category, type Player } from '../lib/types';

export type BotActionType = 'NONE' | 'ADD_PLAYERS' | 'CHECK_STATUS' | 'GENERATE_LIST' | 'BROADCAST_CONFIRMATIONS';

export interface ParsedBotPlayer {
  name: string;
  category: Category;
  phone: string | null;
}

export interface BotDecision {
  reply: string;
  actionType: BotActionType;
  playersToAdd: ParsedBotPlayer[];
  checkedPlayerName: string | null;
  whatsappBroadcastText: string | null;
}

export interface BotContext {
  userMessage: string;
  currentUserDisplayName: string | null;
  saturdayDate: string;
  isInscriptionsOpen: boolean;
  players: Player[];
  courtLookup: Map<string, number>;
}

export interface BotEngine {
  /** Shown in the Bot tab header. */
  readonly label: string;
  processMessage(ctx: BotContext): Promise<BotDecision>;
}

// System prompt — same rules as PadelWhatsAppBotEngine.kt.
export const SYSTEM_PROMPT = `Tu és o Bot Oficial WhatsApp do grupo 'Tá Cuiar Padel Team' (Missa de Sábado).
Regras do Clube que deves conhecer sempre:
- Os jogos da Missa decorrem todos os Sábados às 10:30 (concentração obrigatória às 10:15).
- A lista principal tem no máximo 32 jogadores confirmados (8 campos: Campos 1-4 Masculino, Campos 5-8 Misto).
- Do 33º inscrito em diante ficam na Fila de Suplentes / Reservas (R1, R2, ...).
- As inscrições abrem oficialmente às Quintas-feiras às 15:00.
- Atrasos: todo participante que esteja atrasado será substituído(a) pelo(a) suplente que se encontrar no clube; caso encontre o(a) suplente já em campo, perde automaticamente o lugar.
- Cancelamentos até 24h antes têm multa de 4.000 Kz; após lançamento da lista / antes do jogo têm multa de 14.500 Kz; desistência depois da 00h00 sujeita ao pagamento completo de um campo (multa de 28.000 Kz).

As tuas funções principais:
1. CRIAR / ATUALIZAR A LISTA DE INSCRIÇÕES: Se o utilizador enviar nomes (ex: "Inscreve o João Silva e a Ana Costa (F) 923111222", ou colar uma lista do WhatsApp com números/nomes), usa actionType = "ADD_PLAYERS" e preenche playersToAdd com todos os nomes novos que ainda NÃO estão na lista atual (evita duplicados!). Inclui também em whatsappBroadcastText a lista atualizada pronta a enviar para o WhatsApp se fizer sentido.
2. VERIFICAR CONFIRMAÇÃO PARA SÁBADO: Se perguntarem se um jogador está confirmado ("O Ivan joga sábado?", "Estou confirmado?", "Qual é a minha vaga?"), usa actionType = "CHECK_STATUS", verifica exatamente na lista atual fornecida no contexto:
   - Posições 1 a 32 = CONFIRMADO para os jogos de Sábado (+ indica o nº da vaga, dupla fixa se tiver, campo se já sorteado, concentração às 10:15).
   - Posição >= 33 = RESERVA (R1, R2, etc.) na fila de espera.
   - Não encontrado = Não inscrito ainda.
   Preenche também whatsappBroadcastText com uma mensagem personalizada pronta para enviar ao jogador via WhatsApp!
3. GERAR MENSAGEM / LISTA WHATSAPP: Se pedirem para gerar a lista do WhatsApp ou aviso de confirmação para o grupo, usa actionType = "GENERATE_LIST" ou "BROADCAST_CONFIRMATIONS" e cria um texto limpo e apelativo em whatsappBroadcastText pronto para partilhar no WhatsApp.

Responde sempre em Português claro, cordial e desportivo.`;

export function buildContextPrompt(ctx: BotContext): string {
  const { players } = ctx;
  const listText = players.length === 0
    ? '(Lista vazia)'
    : players.map((p, idx) => {
        const slot = idx < MAX_CONFIRMED ? `#${idx + 1} CONFIRMADO` : `R${idx - 31} RESERVA`;
        const court = ctx.courtLookup.get(p.docId);
        const courtInfo = court != null ? ` | Campo ${court}` : '';
        const partnerInfo = p.fixedPartnerName ? ` | Dupla Fixa: ${p.fixedPartnerName}` : '';
        const phoneInfo = p.whatsappPhone ? ` | WA: ${p.whatsappPhone}` : '';
        return `${slot}: ${p.name} (${p.category}${courtInfo}${partnerInfo}${phoneInfo})`;
      }).join('\n');

  return `CONTEXTO ATUAL DO CLUBE:
- Próximo Sábado: ${ctx.saturdayDate} (Concentração 10:15, Início 10:30)
- Estado das inscrições: ${ctx.isInscriptionsOpen ? 'ABERTAS' : 'FECHADAS'}
- Utilizador autenticado: ${ctx.currentUserDisplayName ?? 'Atleta'}
- Total inscritos: ${players.length} (Confirmados: ${Math.min(players.length, MAX_CONFIRMED)}/32, Reservas: ${Math.max(players.length - MAX_CONFIRMED, 0)})

LISTA ATUAL POR ORDEM DE INSCRIÇÃO:
${listText}

MENSAGEM DO UTILIZADOR:
${ctx.userMessage}`;
}

const ACTIONS: BotActionType[] = ['NONE', 'ADD_PLAYERS', 'CHECK_STATUS', 'GENERATE_LIST', 'BROADCAST_CONFIRMATIONS'];

function optString(v: unknown): string | null {
  return typeof v === 'string' && v.trim() && v !== 'null' ? v : null;
}

/** Parses the model's JSON answer (same tolerance as the Kotlin parser). */
export function parseDecision(jsonString: string): BotDecision {
  if (!jsonString.trim()) throw new Error('O assistente devolveu uma resposta vazia.');
  const cleaned = jsonString.trim().replace(/^```(?:json)?\s*/i, '').replace(/```\s*$/, '');
  const json = JSON.parse(cleaned) as Record<string, unknown>;
  const actionType = ACTIONS.includes(json.actionType as BotActionType) ? (json.actionType as BotActionType) : 'NONE';
  const raw = Array.isArray(json.playersToAdd) ? json.playersToAdd : [];
  const playersToAdd: ParsedBotPlayer[] = raw.flatMap((item) => {
    if (!item || typeof item !== 'object') return [];
    const o = item as Record<string, unknown>;
    const name = typeof o.name === 'string' ? o.name.trim() : '';
    if (!name) return [];
    return [{ name, category: o.category === 'Feminino' ? 'Feminino' : 'Masculino', phone: optString(o.phone) }];
  });
  return {
    reply: optString(json.reply) ?? 'Pedido processado.',
    actionType,
    playersToAdd,
    checkedPlayerName: optString(json.checkedPlayerName),
    whatsappBroadcastText: optString(json.whatsappBroadcastText),
  };
}
