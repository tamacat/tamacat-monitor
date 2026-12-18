<script lang="ts">
  import { t } from '../../lib/boot';
  import Badge from '../ui/Badge.svelte';
  import Status from '../ui/Status.svelte';
  import type { Host } from './host-api.ts';

  let { host }: { host: Pick<Host, 'status' | 'maintenance'> } = $props();
</script>

<Status tone={host.status === 0 ? 'ok' : 'off'}>{t(`host.status.${host.status}`)}</Status>
{#if host.maintenance}<Badge tone="warn">{t('host.maintenance')}</Badge>{/if}
