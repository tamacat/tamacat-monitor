import { ApiError, errorText } from '../../lib/api';
import { t } from '../../lib/boot';
import type { ItemRef } from '../../lib/values';

export interface GraphSeries {
  item: ItemRef;
  source: 'history' | 'trends';
  bucket: number;
  /** [epoch seconds, min, avg, max] */
  points: [number, number | null, number | null, number | null][];
}

export interface HistoryRow {
  itemId: number;
  clock: string;
  ns: number;
  value: string | null;
  logTime?: string | null;
  source?: string;
  severity?: number;
  logEventId?: number;
}

export const MAX_VALUE_DAYS = 31;
export const MAX_GRAPH_DAYS = 732;

/** The first field error of a validation answer, else the general error text. */
export function problemText(e: unknown): string {
  const f = e instanceof ApiError ? Object.values(e.fields)[0] : undefined;
  return f ? t(f) : errorText(e);
}

export const itemLabel = (i: ItemRef, multiHost: boolean): string => (multiHost ? `${i.hostName}: ${i.name}` : i.name);

function csvCell(v: string | number | null | undefined): string {
  const s = v === null || v === undefined ? '' : String(v);
  return /[",\r\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}

export function downloadCsv(rows: HistoryRow[], items: Map<number, ItemRef>): void {
  const hasLog = rows.some((r) => r.logEventId !== undefined);
  const lines: (string | number | null | undefined)[][] = [['clock', 'ns', 'host', 'item', 'key', 'value', ...(hasLog ? ['logTime', 'source', 'severity', 'logEventId'] : [])]];
  for (const r of rows) {
    const i = items.get(r.itemId);
    lines.push([r.clock, r.ns, i?.host, i?.name, i?.key, r.value, ...(hasLog ? [r.logTime, r.source, r.severity, r.logEventId] : [])]);
  }
  // the byte order mark makes Excel read UTF-8
  const blob = new Blob(['\ufeff' + lines.map((l) => l.map(csvCell).join(',')).join('\r\n')], { type: 'text/csv;charset=utf-8' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = `history-${new Date().toISOString().replace(/[:.]/g, '-')}.csv`;
  a.click();
  URL.revokeObjectURL(a.href);
}
