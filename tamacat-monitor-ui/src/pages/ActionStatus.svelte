<script lang="ts">
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import { statusText, type Action } from './action-api.ts';

  let { action }: { action: Action } = $props();
</script>

<Status tone={action.status === 0 ? 'ok' : 'off'}>{statusText(action)}</Status>
