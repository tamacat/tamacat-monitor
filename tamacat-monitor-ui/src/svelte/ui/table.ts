// Filtering, sorting and preferences of DataTable (no DOM; tested with node --test).
import type { Snippet } from 'svelte';

export interface Column<T> {
  id: string;
  header: string;
  /** text shown, and matched by the filters unless {@code filter} is given */
  text: (row: T) => string;
  /** richer content than the text */
  cell?: Snippet<[T]>;
  /** text matched by the filters; false: the column is not filtered on */
  filter?: ((row: T) => string) | false;
  /** sort key (default: the filter text, else the text); false: the column is not sorted by */
  sort?: ((row: T) => string | number) | false;
  /** few distinct values: the filter offers them */
  enumerated?: boolean;
  width?: number;
  /** long text: always on several lines */
  wrap?: boolean;
  /** identifies the row: always shown */
  rowHeader?: boolean;
  /** hidden until shown in the preferences */
  hidden?: boolean;
}

export interface ColumnFilter {
  /** any of these values (enumerated columns) */
  values?: string[];
  /** contains this text (other columns) */
  text?: string;
  /** rows that do not match */
  not?: boolean;
}

export interface Filter {
  /** words that must all occur in some column */
  q: string;
  columns: Record<string, ColumnFilter>;
}

export const emptyFilter = (): Filter => ({ q: '', columns: {} });
export const isFiltered = (f: Filter): boolean => f.q.trim() !== '' || Object.keys(f.columns).length > 0;

export function filterText<T>(c: Column<T>): ((row: T) => string) | null {
  return c.filter === false ? null : c.filter ?? c.text;
}

function matches(text: string, f: ColumnFilter): boolean {
  const hit = f.values ? f.values.includes(text) : text.toLowerCase().includes((f.text ?? '').toLowerCase());
  return f.not ? !hit : hit;
}

export function applyFilter<T>(rows: readonly T[], columns: Column<T>[], f: Filter): readonly T[] {
  if (!isFiltered(f)) return rows;
  const words = f.q.toLowerCase().split(/\s+/).filter(Boolean);
  const texts = columns.map(filterText).filter((x) => x !== null);
  const own = columns.flatMap((c) => {
    const text = filterText(c);
    return f.columns[c.id] && text ? [{ text, f: f.columns[c.id] }] : [];
  });
  return rows.filter((row) => {
    if (!own.every((o) => matches(o.text(row), o.f))) return false;
    if (words.length === 0) return true;
    const all = texts.map((x) => x(row).toLowerCase());
    return words.every((w) => all.some((v) => v.includes(w)));
  });
}

/** Distinct values of an enumerated column with their number of rows, by value. */
export function choices<T>(rows: readonly T[], c: Column<T>): { value: string; count: number }[] {
  const text = filterText(c);
  const n = new Map<string, number>();
  if (text) for (const r of rows) n.set(text(r), (n.get(text(r)) ?? 0) + 1);
  return [...n].map(([value, count]) => ({ value, count })).sort((a, b) => compare(a.value, b.value));
}

export function compare(a: string | number, b: string | number): number {
  if (typeof a === 'number' && typeof b === 'number') return a - b;
  return String(a).localeCompare(String(b), undefined, { numeric: true, sensitivity: 'base' });
}

export interface Sort {
  column: string;
  descending: boolean;
}

export function applySort<T>(rows: readonly T[], columns: Column<T>[], s: Sort | null): readonly T[] {
  const c = s && columns.find((x) => x.id === s.column);
  if (!s || !c || c.sort === false) return rows;
  const key = c.sort ?? filterText(c) ?? c.text;
  const keyed = rows.map((row, i) => ({ row, i, k: key(row) }));
  keyed.sort((a, b) => (s.descending ? compare(b.k, a.k) : compare(a.k, b.k)) || a.i - b.i);
  return keyed.map((x) => x.row);
}

/** Same shape (and storage) as the preferences of the Cloudscape table, so both versions of a page share them. */
export interface Prefs {
  pageSize: number;
  wrapLines: boolean;
  stripedRows: boolean;
  stickyFirst: number;
  contentDisplay: { id: string; visible: boolean }[];
  widths: Record<string, number>;
}

/** Stored preferences merged with the current columns (new columns appended, removed ones dropped). */
export function mergePrefs<T>(stored: Partial<Prefs> | null, columns: Column<T>[]): Prefs {
  const known = new Set(columns.map((c) => c.id));
  const display = (stored?.contentDisplay ?? []).filter((d) => known.has(d.id)).map((d) => ({ ...d }));
  for (const c of columns) {
    if (!display.some((d) => d.id === c.id)) display.push({ id: c.id, visible: !c.hidden });
  }
  return {
    pageSize: stored?.pageSize ?? 50,
    wrapLines: stored?.wrapLines ?? false,
    stripedRows: stored?.stripedRows ?? false,
    stickyFirst: stored?.stickyFirst ?? 0,
    contentDisplay: display,
    widths: { ...stored?.widths },
  };
}

export function readStore<V>(key: string, fallback: V): V {
  try {
    const v = window.localStorage.getItem(key);
    return v ? (JSON.parse(v) as V) : fallback;
  } catch {
    return fallback;
  }
}

export function writeStore(key: string, value: unknown): void {
  try {
    window.localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // storage unavailable: kept until the page is left
  }
}
