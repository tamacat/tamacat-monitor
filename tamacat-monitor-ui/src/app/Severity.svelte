<script lang="ts">
  import { severityLabel } from '../lib/zabbix';
  import Status from '@tamacat/svelte-ui/Status.svelte';

  /** Severity of a problem; {@code count}: the number of problems with it. */
  let { value, count }: { value: number; count?: number } = $props();
</script>

<Status tone={value >= 4 ? 'bad' : value >= 2 ? 'warn' : value === 1 ? 'info' : 'off'}>{severityLabel(value)}{count === undefined ? '' : ` ${count}`}</Status>
