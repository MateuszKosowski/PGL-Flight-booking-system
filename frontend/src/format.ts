const dateTime = new Intl.DateTimeFormat('pl-PL', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
});

export function formatDateTime(iso: string): string {
  return dateTime.format(new Date(iso));
}

export function formatDuration(minutes: number): string {
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  if (h === 0) return `${m} min`;
  return m === 0 ? `${h} h` : `${h} h ${m} min`;
}

/** "2026-12-24T07:15:00" -> "2026-12-24T07:15" (format pola <input type="datetime-local">). */
export function toDateTimeInput(iso: string): string {
  return iso.slice(0, 16);
}

export const tripTypeLabel = {
  ONE_WAY: 'W jedną stronę',
  ROUND_TRIP: 'Lot + powrót',
} as const;
