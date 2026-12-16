// Schedule rules ported from PadelViewModel.areInscriptionsOpen /
// getNextOpeningDateTime and DashboardAndInscriptions.kt helpers.
// Games: every Saturday at 10:30 (gathering 10:15).
// Inscriptions open on Thursday at 15:00 and close when the game starts.

const SATURDAY = 6;
const MONTHS_SHORT = ['Jan', 'Fev', 'Mar', 'Abr', 'Mai', 'Jun', 'Jul', 'Ago', 'Set', 'Out', 'Nov', 'Dez'];
export const MONTHS_LONG = [
  'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
  'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
];

/** Next Saturday 10:30 game (today if it's Saturday before 10:30). */
export function nextSaturdayGame(now: Date = new Date()): Date {
  const daysToSaturday = (SATURDAY - now.getDay() + 7) % 7;
  const pastStart = now.getHours() > 10 || (now.getHours() === 10 && now.getMinutes() >= 30);
  const corrected = daysToSaturday === 0 && pastStart ? 7 : daysToSaturday;
  const game = new Date(now);
  game.setDate(game.getDate() + corrected);
  game.setHours(10, 30, 0, 0);
  return game;
}

/** Thursday 15:00 before the next game. */
export function openingTimeFor(game: Date): Date {
  const opening = new Date(game);
  opening.setDate(opening.getDate() - 2);
  opening.setHours(15, 0, 0, 0);
  return opening;
}

export function areInscriptionsOpen(now: Date = new Date()): boolean {
  const game = nextSaturdayGame(now);
  const opening = openingTimeFor(game);
  return now.getTime() >= opening.getTime() && now.getTime() < game.getTime();
}

export function getNextOpeningDateTime(now: Date = new Date()): string {
  const opening = openingTimeFor(nextSaturdayGame(now));
  return `Quinta-feira, ${opening.getDate()} de ${MONTHS_SHORT[opening.getMonth()]} às 15:00`;
}

export function getNextSaturdayDate(now: Date = new Date()): string {
  const game = nextSaturdayGame(now);
  return `Sábado, ${game.getDate()} de ${MONTHS_LONG[game.getMonth()]}`;
}

export function getCountdownString(now: Date = new Date()): string {
  const diffMs = nextSaturdayGame(now).getTime() - now.getTime();
  if (diffMs <= 0) return 'MISSA EM ANDAMENTO! 🎾';
  const totalMinutes = Math.floor(diffMs / 60_000);
  const days = Math.floor(totalMinutes / (60 * 24));
  const hours = Math.floor(totalMinutes / 60) % 24;
  const minutes = totalMinutes % 60;
  return days > 0 ? `${days}d ${hours}h ${minutes}m` : `${hours}h ${minutes}m`;
}
