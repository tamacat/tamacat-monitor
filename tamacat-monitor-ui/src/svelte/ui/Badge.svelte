<script lang="ts">
  import type { Snippet } from 'svelte';

  let { tone = 'muted', children }: { tone?: 'ok' | 'bad' | 'warn' | 'info' | 'accent' | 'muted'; children: Snippet } = $props();
</script>

<span class="badge {tone}">{@render children()}</span>

<style>
  .badge {
    display: inline-flex;
    align-items: center;
    padding: 0 8px;
    border-radius: 999px;
    font-size: var(--fs-s);
    font-weight: 600;
    white-space: nowrap;
    background: var(--muted-bg);
    color: var(--fg-2);
  }
  .ok { background: var(--ok-bg); color: var(--ok); }
  .bad { background: var(--bad-bg); color: var(--bad); }
  .warn { background: var(--warn-bg); color: var(--warn); }
  .info { background: var(--info-bg); color: var(--info); }
  .accent { background: var(--accent-bg); color: var(--accent); }
</style>
