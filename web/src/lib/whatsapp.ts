// WhatsApp helpers ported from WhatsAppLauncher (PadelWhatsAppBotEngine.kt).
// On the web, messages open through wa.me links: the WhatsApp app on phones,
// WhatsApp Web / Desktop on computers.

import { MAX_CONFIRMED, type Player } from './types';
import { MONTHS_LONG, nextSaturdayGame } from './schedule';

export function normalizePhoneForWhatsApp(rawPhone: string | null | undefined): string | null {
  const digits = (rawPhone ?? '').replace(/\D/g, '');
  if (digits.length < 7) return null;
  if (digits.startsWith('244') && digits.length >= 12) return digits;
  if (digits.length === 9 && digits.startsWith('9')) return `244${digits}`; // Angola mobile
  return digits;
}

export function whatsAppShareUrl(message: string): string {
  return `https://wa.me/?text=${encodeURIComponent(message)}`;
}

export function whatsAppDirectUrl(phone: string | null | undefined, message: string): string {
  const normalized = normalizePhoneForWhatsApp(phone);
  return normalized
    ? `https://wa.me/${normalized}?text=${encodeURIComponent(message)}`
    : whatsAppShareUrl(message);
}

export function openWhatsApp(url: string): void {
  window.open(url, '_blank', 'noopener,noreferrer');
}

export function computeSaturdayDateString(now: Date = new Date()): string {
  const game = nextSaturdayGame(now);
  return `Sábado, ${game.getDate()} de ${MONTHS_LONG[game.getMonth()]}`;
}

export function buildPlayerStatusMessage(
  player: Player,
  indexInList: number,
  assignedCourtNumber: number | undefined,
  partnerName: string | null | undefined,
  saturdayDate: string
): string {
  const isConfirmed = indexInList >= 0 && indexInList < MAX_CONFIRMED;
  if (isConfirmed) {
    const courtPart = assignedCourtNumber != null ? `\n🏟️ Campo atribuído: *Campo ${assignedCourtNumber}*` : '';
    const partnerPart = partnerName ? `\n🤝 Dupla fixa: *${partnerName}*` : '';
    return [
      '🎾 *TÁ CUIAR PADEL TEAM — MISSA DE SÁBADO*',
      `Olá *${player.name}*!`,
      `✅ A tua inscrição está *CONFIRMADA* na vaga *#${indexInList + 1}/32* para *${saturdayDate}*.${courtPart}${partnerPart}`,
      '⏰ Concentração: *10:15* | Início dos jogos: *10:30*.',
      'Boa Missa! 🏆',
    ].join('\n');
  }
  const reserveNum = Math.max(indexInList - 31, 1);
  return [
    '🎾 *TÁ CUIAR PADEL TEAM — MISSA DE SÁBADO*',
    `Olá *${player.name}*!`,
    `⏳ Estás na lista de *SUPLENTES / RESERVA (R${reserveNum})* para *${saturdayDate}*.`,
    'Assim que abrir uma vaga nos 32 confirmados, avisamos-te por aqui!',
  ].join('\n');
}

export function buildFullInscriptionsWhatsAppList(players: Player[], saturdayDate: string): string {
  const confirmed = players.slice(0, MAX_CONFIRMED);
  const reserves = players.slice(MAX_CONFIRMED);
  const lines: string[] = [
    '🎾 *TÁ CUIAR PADEL TEAM — MISSA DE SÁBADO*',
    `📅 *${saturdayDate}*`,
    '⏰ Concentração: 10:15 | Jogos: 10:30',
    '',
    `✅ *CONFIRMADOS (${confirmed.length}/32):*`,
  ];
  if (confirmed.length === 0) {
    lines.push('_Ainda sem inscritos._');
  } else {
    confirmed.forEach((p, idx) => {
      const cat = p.category === 'Feminino' ? '♀' : '♂';
      const pair = p.fixedPartnerName ? ` (c/ ${p.fixedPartnerName})` : '';
      lines.push(`${idx + 1}. ${p.name} ${cat}${pair}`);
    });
  }
  if (reserves.length > 0) {
    lines.push('', `⏳ *SUPLENTES / RESERVAS (${reserves.length}):*`);
    reserves.forEach((p, idx) => {
      const cat = p.category === 'Feminino' ? '♀' : '♂';
      lines.push(`R${idx + 1}. ${p.name} ${cat}`);
    });
  }
  return lines.join('\n').trim();
}

export async function copyToClipboard(text: string): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    // Fallback for older browsers / insecure contexts.
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.style.position = 'fixed';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.select();
    const ok = document.execCommand('copy');
    ta.remove();
    return ok;
  }
}
