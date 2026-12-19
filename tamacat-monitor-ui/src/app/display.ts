// Display settings of this browser (kept in localStorage): color theme, light / dark mode, text size and spacing.
export const THEMES = ['tamacat', 'forest', 'sunset', 'slate', 'standard'] as const;
export const MODES = ['auto', 'light', 'dark'] as const;
export const DENSITIES = ['compact', 'dense', 'standard'] as const;

export interface DisplaySettings {
  color: (typeof THEMES)[number];
  mode: (typeof MODES)[number];
  density: (typeof DENSITIES)[number];
}

export const DEFAULTS: DisplaySettings = { color: 'tamacat', mode: 'auto', density: 'compact' };

/** theme: what the density was stored as before the color themes */
type Stored = Partial<DisplaySettings> & { theme?: string };

const KEY = 'tmon.display';
const dark = window.matchMedia('(prefers-color-scheme: dark)');

export function loadDisplay(): DisplaySettings {
  let v: Stored | null = null;
  try {
    v = JSON.parse(window.localStorage.getItem(KEY) ?? 'null') as Stored | null;
  } catch {
    // unreadable: defaults
  }
  return {
    color: THEMES.find((x) => x === v?.color) ?? DEFAULTS.color,
    mode: MODES.find((x) => x === v?.mode) ?? DEFAULTS.mode,
    density: DENSITIES.find((x) => x === (v?.density ?? v?.theme)) ?? DEFAULTS.density,
  };
}

let current = DEFAULTS;

export function saveDisplay(s: DisplaySettings): void {
  try {
    window.localStorage.setItem(KEY, JSON.stringify(s));
  } catch {
    // storage unavailable: the settings last until the page is left
  }
  applyDisplay(s);
}

export function applyDisplay(s: DisplaySettings): void {
  current = s;
  const root = document.documentElement;
  root.dataset.color = s.color;
  root.dataset.theme = s.mode === 'dark' || (s.mode === 'auto' && dark.matches) ? 'dark' : 'light';
  root.dataset.density = s.density;
}

/** At start: the saved settings; changes of the system and of another tab are followed. */
export function initDisplay(): void {
  applyDisplay(loadDisplay());
  dark.addEventListener('change', () => applyDisplay(current));
  window.addEventListener('storage', (e) => {
    if (e.key === KEY) applyDisplay(loadDisplay());
  });
}
