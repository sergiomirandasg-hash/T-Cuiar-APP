import { describe, expect, it } from 'vitest';
import { normalizeE164Phone } from '../data/auth';
import { buildFullInscriptionsWhatsAppList, normalizePhoneForWhatsApp, whatsAppDirectUrl } from './whatsapp';

describe('phones', () => {
  it('normalises Angolan numbers for wa.me', () => {
    expect(normalizePhoneForWhatsApp('923 423 061')).toBe('244923423061');
    expect(normalizePhoneForWhatsApp('+244 923 423 061')).toBe('244923423061');
    expect(normalizePhoneForWhatsApp('123')).toBeNull();
    expect(whatsAppDirectUrl('923423061', 'Olá *x*')).toBe('https://wa.me/244923423061?text=Ol%C3%A1%20*x*');
  });
  it('normalises E.164 for SMS login', () => {
    expect(normalizeE164Phone('923423061')).toBe('+244923423061');
    expect(normalizeE164Phone('00351912345678')).toBe('+351912345678');
    expect(normalizeE164Phone('abc')).toBeNull();
  });
});

describe('WhatsApp list', () => {
  it('numbers confirmed players and reserves', () => {
    const players = Array.from({ length: 33 }, (_, i) => ({
      docId: `${i}`, userId: 'u', name: `P${i + 1}`, category: (i % 2 ? 'Feminino' : 'Masculino') as 'Feminino' | 'Masculino',
      inscribedAtMs: i, confirmedNotified: false, fixedPartnerName: i === 0 ? 'P2' : null,
    }));
    const text = buildFullInscriptionsWhatsAppList(players, 'Sábado, 19 de Dezembro');
    expect(text).toContain('✅ *CONFIRMADOS (32/32):*');
    expect(text).toContain('1. P1 ♂ (c/ P2)');
    expect(text).toContain('R1. P33 ♂');
  });
});
