// Display settings of this browser (kept in localStorage): text size and spacing, light / dark mode.
export const THEMES = ['compact', 'dense', 'standard'] as const;
export const MODES = ['auto', 'light', 'dark'] as const;

export interface DisplaySettings {
  theme: (typeof THEMES)[number];
  mode: (typeof MODES)[number];
}

const KEY = 'tmon.display';
const dark = window.matchMedia('(prefers-color-scheme: dark)');
dark.addEventListener('change', () => applyDisplay());

export function loadDisplay(): DisplaySettings {
  let v: Partial<DisplaySettings> = {};
  try {
    v = JSON.parse(window.localStorage.getItem(KEY) ?? '{}') as Partial<DisplaySettings>;
  } catch {
    // unreadable: defaults
  }
  return {
    theme: THEMES.find((x) => x === v.theme) ?? 'compact',
    mode: MODES.find((x) => x === v.mode) ?? 'auto',
  };
}

export function saveDisplay(s: DisplaySettings): void {
  try {
    window.localStorage.setItem(KEY, JSON.stringify(s));
  } catch {
    // storage unavailable: the settings last until the page is left
  }
  applyDisplay(s);
}

export function applyDisplay(s: DisplaySettings = loadDisplay()): void {
  const root = document.documentElement;
  root.dataset.theme = s.mode === 'dark' || (s.mode === 'auto' && dark.matches) ? 'dark' : 'light';
  root.dataset.density = s.theme;
}
