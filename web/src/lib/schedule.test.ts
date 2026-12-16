import { describe, expect, it } from 'vitest';
import { areInscriptionsOpen, getCountdownString, getNextOpeningDateTime, getNextSaturdayDate, nextSaturdayGame } from './schedule';

// Dec 2026: Thu 17, Fri 18, Sat 19
const at = (d: number, h: number, m = 0) => new Date(2026, 11, d, h, m);

describe('schedule', () => {
  it('finds the next Saturday 10:30', () => {
    expect(nextSaturdayGame(at(16, 9))).toEqual(at(19, 10, 30));
    expect(nextSaturdayGame(at(19, 10, 29))).toEqual(at(19, 10, 30));
    expect(nextSaturdayGame(at(19, 10, 30))).toEqual(at(26, 10, 30));
  });

  it('opens Thursday 15:00 and closes Saturday 10:30', () => {
    expect(areInscriptionsOpen(at(17, 14, 59))).toBe(false);
    expect(areInscriptionsOpen(at(17, 15, 0))).toBe(true);
    expect(areInscriptionsOpen(at(18, 22))).toBe(true);
    expect(areInscriptionsOpen(at(19, 10, 29))).toBe(true);
    expect(areInscriptionsOpen(at(19, 10, 30))).toBe(false);
    expect(areInscriptionsOpen(at(20, 12))).toBe(false);
  });

  it('formats dates in Portuguese', () => {
    expect(getNextSaturdayDate(at(16, 9))).toBe('Sábado, 19 de Dezembro');
    expect(getNextOpeningDateTime(at(16, 9))).toBe('Quinta-feira, 17 de Dez às 15:00');
    expect(getCountdownString(at(18, 9, 0))).toBe('1d 1h 30m');
    expect(getCountdownString(at(19, 9, 0))).toBe('1h 30m');
  });
});
