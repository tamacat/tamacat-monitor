<script lang="ts">
  import { t } from '../lib/boot';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { Tenant } from './tenant-api.ts';

  let { status }: { status: Tenant['status'] } = $props();
</script>

<Status tone={status === 'ACTIVE' ? 'ok' : 'off'}>{t(`tenant.status.${status}`)}</Status>
