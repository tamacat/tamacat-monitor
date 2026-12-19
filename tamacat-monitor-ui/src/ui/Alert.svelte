<script lang="ts">
  import type { Snippet } from 'svelte';
  import Icon from './Icon.svelte';
  import { labels } from './labels.ts';

  let { tone = 'info', onclose, children }: { tone?: 'ok' | 'bad' | 'warn' | 'info'; onclose?: () => void; children: Snippet } = $props();
</script>

<div class="alert {tone}" role={tone === 'bad' ? 'alert' : 'status'}>
  <div class="text">{@render children()}</div>
  {#if onclose}<button type="button" class="ghost icon" aria-label={labels.close} onclick={onclose}><Icon name="close" /></button>{/if}
</div>

<style>
  .alert {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 6px 12px;
    border-radius: var(--radius);
    border: 1px solid currentColor;
  }
  .text {
    flex: 1;
    min-width: 0;
    overflow-wrap: anywhere;
  }
  button {
    color: inherit;
  }
  .ok { background: var(--ok-bg); color: var(--ok); }
  .bad { background: var(--bad-bg); color: var(--bad); }
  .warn { background: var(--warn-bg); color: var(--warn); }
  .info { background: var(--info-bg); color: var(--info); }
</style>
