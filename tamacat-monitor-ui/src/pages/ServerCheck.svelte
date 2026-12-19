<script lang="ts">
  import { t } from '../lib/boot';
  import type { ZabbixServer } from '../lib/types';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import { checkText } from './server-api.ts';

  /** Whether the server answered the last connection check. */
  let { server }: { server: ZabbixServer } = $props();
  const TONES = { OK: 'ok', UNSUPPORTED: 'warn', ERROR: 'bad' } as const;
</script>

{#if !server.enabled}<Status tone="off">{t('status.disabled')}</Status>{:else}
  <Status tone={server.lastStatus ? TONES[server.lastStatus] : 'off'}>{checkText(server)}</Status>
{/if}
