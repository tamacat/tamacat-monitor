<script lang="ts">
  import { formatDateTime, t } from '../lib/boot';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { ServerCard } from './dashboard-api.ts';

  /** Whether a server answered, with the time of the figures when they are old. */
  let { c }: { c: ServerCard } = $props();

  const KEYS: Record<string, string> = { TIMEOUT: 'dashboard.status.timeout', QUERY_ERROR: 'dashboard.status.queryError', UNKNOWN: 'server.status.unknown' };
</script>

<div>
  <Status tone={c.status === 'OK' ? 'ok' : c.status === 'UNSUPPORTED' ? 'warn' : c.status === 'UNKNOWN' ? 'off' : 'bad'}>{t(KEYS[c.status] ?? `server.status.${c.status}`)}</Status>
  {#if c.status !== 'OK' && c.stale && c.collectedAt}<div class="muted small">{t('dashboard.lastKnown', { time: formatDateTime(c.collectedAt) })}</div>{/if}
</div>
