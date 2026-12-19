<script lang="ts">
  import type { Snippet } from 'svelte';

  /** State of an object: a symbol that differs in shape as well as in color, and the text. */
  let { tone, children }: { tone: 'ok' | 'bad' | 'warn' | 'info' | 'off'; children: Snippet } = $props();
  const SHAPES = {
    ok: 'M4.5 8.3l2.3 2.3 4.7-5',
    bad: 'M5.5 5.5l5 5M10.5 5.5l-5 5',
    warn: 'M8 4.5v4M8 11.2v.1',
    info: 'M8 7.5v4M8 4.8v.1',
    off: 'M5 8h6',
  };
</script>

<span class="status {tone}">
  <svg viewBox="0 0 16 16" width="14" height="14" aria-hidden="true"><circle cx="8" cy="8" r="6.7" /><path d={SHAPES[tone]} /></svg>
  {@render children()}
</span>

<style>
  .status {
    display: inline-flex;
    align-items: center;
    gap: 5px;
  }
  svg {
    flex: none;
    fill: none;
    stroke: currentColor;
    stroke-width: 1.6;
    stroke-linecap: round;
    stroke-linejoin: round;
  }
  .ok { color: var(--ok); }
  .bad { color: var(--bad); }
  .warn { color: var(--warn); }
  .info { color: var(--info); }
  .off { color: var(--fg-3); }
</style>
