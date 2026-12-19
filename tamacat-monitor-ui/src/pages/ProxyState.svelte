<script lang="ts">
  import { t } from '../lib/boot';
  import Status from '@tamacat/svelte-ui/Status.svelte';

  /** Zabbix 6.0 does not store the state: it is estimated, marked with "*". */
  let { value, zabbixVersion }: { value: number; zabbixVersion?: string } = $props();
  const estimated = $derived(zabbixVersion === '6.0');
</script>

<span title={estimated ? t('proxy.stateEstimated') : undefined}>
  <Status tone={value === 2 ? 'ok' : value === 1 ? 'bad' : 'off'}>{t(`proxy.state.${value}`)}{estimated ? ' *' : ''}</Status>
</span>
