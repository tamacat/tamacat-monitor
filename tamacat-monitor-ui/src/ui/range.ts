// Periods: relative to now ("last 3 hours") or between two instants.
export type Unit = 'minute' | 'hour' | 'day' | 'year';
export type Period = { type: 'relative'; amount: number; unit: Unit } | { type: 'absolute'; from: string; to: string };

const MS: Record<Unit, number> = { minute: 6e4, hour: 3.6e6, day: 8.64e7, year: 365 * 8.64e7 };
export const DAY = MS.day;

/** The period as epoch milliseconds. */
export function toInstants(p: Period, now = Date.now()): [number, number] {
  return p.type === 'absolute' ? [Date.parse(p.from), Date.parse(p.to)] : [now - p.amount * MS[p.unit], now];
}

export const samePeriod = (a: Period, b: Period): boolean => JSON.stringify(a) === JSON.stringify(b);

/** "3 hours" in the language of the locale. */
export function amountText(amount: number, unit: Unit, locale: string): string {
  return new Intl.NumberFormat(locale, { style: 'unit', unit, unitDisplay: 'long' }).format(amount);
}

/** Value of an <input type="datetime-local"> in local time, to the minute. */
export function toLocalInput(ms: number): string {
  const d = new Date(ms);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
}
