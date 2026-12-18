// Messages at the top of the page; "tmon.flash" holds one for the next page (see shell/Shell.tsx).
type Tone = 'ok' | 'bad' | 'warn' | 'info';

const TONES: Record<string, Tone> = { success: 'ok', error: 'bad', warning: 'warn' };
let last = 0;

export const flashes = $state<{ id: number; tone: Tone; text: string }[]>([]);

export function flash(tone: Tone, text: string): void {
  flashes.unshift({ id: ++last, tone, text });
  flashes.splice(5);
}

export function dismiss(id: number): void {
  const i = flashes.findIndex((f) => f.id === id);
  if (i >= 0) flashes.splice(i, 1);
}

/** Keeps a message for the next page of this tab (e.g. "deleted" after leaving a detail page). */
export function flashNextPage(type: 'success' | 'error' | 'warning' | 'info', content: string): void {
  try {
    window.sessionStorage.setItem('tmon.flash', JSON.stringify({ type, content }));
  } catch {
    // storage unavailable: the message is lost
  }
}

try {
  const v = window.sessionStorage.getItem('tmon.flash');
  if (v) {
    window.sessionStorage.removeItem('tmon.flash');
    const m = JSON.parse(v) as { type: string; content: string };
    flash(TONES[m.type] ?? 'info', m.content);
  }
} catch {
  // unreadable storage
}
