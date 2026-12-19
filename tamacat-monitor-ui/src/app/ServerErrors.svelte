<script lang="ts">
  import { t } from '../lib/boot';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';

  /** Servers that did not answer, and those whose rows reached the limit (more may exist). */
  let { failed = [], truncated, limit }: { failed?: { serverName: string; error: string }[]; truncated: string[]; limit: number } = $props();
</script>

{#if failed.length > 0}<Alert tone="warn"><b>{t('filter.partialResult')}</b> {failed.map((f) => `${f.serverName}: ${t(f.error)}`).join(' / ')}</Alert>{/if}
{#if truncated.length > 0}<Alert>{t('table.limitReached', { servers: truncated.join(', '), limit })}</Alert>{/if}
