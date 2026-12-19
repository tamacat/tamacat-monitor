// Scales and ticks of LineChart (no DOM; tested with node --test).
export interface Point {
  /** epoch milliseconds */
  x: number;
  y: number;
  min?: number;
  max?: number;
}

export interface Series {
  name: string;
  points: Point[];
  /** a value of this series as text */
  format: (v: number) => string;
}

/** Round values covering [min, max]; base 1024 gives round KiB / MiB / ... */
export function valueTicks(min: number, max: number, count: number, base: 1000 | 1024 = 1000): number[] {
  if (min === max) {
    const pad = Math.abs(min) * 0.1 || 1;
    max += pad;
    min = min >= 0 ? Math.max(0, min - pad) : min - pad;
  }
  const size = Math.max(Math.abs(min), Math.abs(max));
  const unit = base === 1024 && size >= 1024 ? 1024 ** Math.floor(Math.log(size) / Math.log(1024)) : 1;
  const raw = (max - min) / unit / count;
  const mag = 10 ** Math.floor(Math.log10(raw));
  const step = [1, 2, 2.5, 5, 10].map((m) => m * mag).find((s) => s >= raw * 0.999) ?? 10 * mag;
  const first = Math.floor(min / unit / step + 1e-9);
  const last = Math.ceil(max / unit / step - 1e-9);
  return Array.from({ length: last - first + 1 }, (_, i) => Number(((first + i) * step).toPrecision(12)) * unit);
}

type TimeStep = { unit: 'minute' | 'day' | 'month'; n: number; ms: number };
const MIN = 6e4;
const DAY = 8.64e7;
const STEPS: TimeStep[] = [
  ...[1, 2, 5, 10, 15, 30, 60, 120, 180, 360, 720].map((n) => ({ unit: 'minute' as const, n, ms: n * MIN })),
  ...[1, 2, 7, 14].map((n) => ({ unit: 'day' as const, n, ms: n * DAY })),
  ...[1, 2, 3, 6, 12].map((n) => ({ unit: 'month' as const, n, ms: n * 30 * DAY })),
];

/** Ticks at round local times (minutes of the day, days, months) inside [from, to]. */
export function timeTicks(from: number, to: number, count: number): { ticks: number[]; unit: TimeStep['unit'] } {
  const step = STEPS.find((s) => (to - from) / s.ms <= count) ?? { unit: 'month', n: 12 * Math.ceil((to - from) / count / (365 * DAY)), ms: 0 };
  const d = new Date(from);
  const ticks: number[] = [];
  const start = step.unit === 'month' ? new Date(d.getFullYear(), 0, 1) : new Date(d.getFullYear(), d.getMonth(), d.getDate());
  // counted from local midnight / January 1st with the calendar, so daylight saving changes do not shift them
  for (let i = 0; i < 10000; i++) {
    const n = i * step.n;
    const t =
      step.unit === 'minute' ? new Date(start.getFullYear(), start.getMonth(), start.getDate(), 0, n)
      : step.unit === 'day' ? new Date(start.getFullYear(), start.getMonth(), start.getDate() + n)
      : new Date(start.getFullYear(), n, 1);
    if (t.getTime() > to) break;
    if (t.getTime() >= from && t.getTime() !== ticks.at(-1)) ticks.push(t.getTime());
  }
  return { ticks, unit: step.unit };
}

/** Index of the point nearest to x (points sorted by x); -1 when there is none. */
export function nearest(points: readonly { x: number }[], x: number): number {
  let lo = 0;
  let hi = points.length - 1;
  if (hi < 0) return -1;
  while (lo < hi) {
    const mid = (lo + hi) >> 1;
    if (points[mid].x < x) lo = mid + 1;
    else hi = mid;
  }
  return lo > 0 && x - points[lo - 1].x <= points[lo].x - x ? lo - 1 : lo;
}
