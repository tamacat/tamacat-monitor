<script lang="ts">
  import { t } from '../lib/boot';
  import type { ServerRef } from '../lib/zabbix';
  import MultiSelect from '@tamacat/svelte-ui/MultiSelect.svelte';
  import { useServers } from './servers.svelte.ts';

  /** Accessible Zabbix servers (or the given ones of them); none chosen means all. */
  let { selected, onchange, only = () => true }: { selected: number[]; onchange: (ids: number[]) => void; only?: (s: ServerRef) => boolean } = $props();

  const servers = useServers();
</script>

<MultiSelect
  label={t('field.server')}
  placeholder={t('filter.allServers')}
  empty={t(servers.loading ? 'common.loading' : 'filter.noServer')}
  options={servers.list.filter(only).map((s) => ({ value: String(s.serverId), label: s.name, description: `Zabbix ${s.zabbixVersion}` }))}
  values={selected.map(String)}
  onchange={(v) => onchange(v.map(Number))} />
