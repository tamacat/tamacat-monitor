<script lang="ts">
  import { label } from '../lib/zabbix';
  import Status from '@tamacat/svelte-ui/Status.svelte';

  let { value }: { value: number | undefined } = $props();
</script>

{#if value === undefined}-{:else}<Status tone={value === 1 ? 'ok' : value === 2 ? 'bad' : 'off'}>{label('available', value)}</Status>{/if}
