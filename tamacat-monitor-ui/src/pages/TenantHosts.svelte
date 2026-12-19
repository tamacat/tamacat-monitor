<script lang="ts">
  import { t } from '../lib/boot';
  import { hostHref, type WithServer } from '../lib/zabbix';
  import type { MultiList } from '../app/multi.svelte.ts';
  import ReloadButton from '../app/ReloadButton.svelte';
  import ServerErrors from '../app/ServerErrors.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import type { Host } from './host-api.ts';
  import HostStatus from './HostStatus.svelte';

  /** Hosts read with the ranges of a tenant. */
  let { list }: { list: MultiList<Host> } = $props();
  type Row = WithServer<Host>;

  const columns: Column<Row>[] = [
    { id: 'name', header: t('field.name'), text: (h) => h.name, cell: name, rowHeader: true, width: 260 },
    { id: 'server', header: t('field.server'), text: (h) => h.serverName, enumerated: true },
    { id: 'status', header: t('field.status'), text: (h) => t(`host.status.${h.status}`), cell: status, enumerated: true, width: 190 },
    { id: 'groups', header: t('field.hostGroups'), text: (h) => h.groups.join(', '), width: 260 },
  ];
</script>

{#snippet name(h: Row)}<a href={hostHref(h.serverId, h.hostId)}>{h.name}</a>{/snippet}
{#snippet status(h: Row)}<HostStatus host={h} />{/snippet}

<ServerErrors failed={list.failed} truncated={list.truncated} limit={list.limit} />
<DataTable tableId="tenant-hosts" rows={list.rows} {columns} loading={list.loading} key={(h) => `${h.serverId}:${h.hostId}`} empty={t('host.empty')} defaultSort={{ column: 'name', descending: false }}>
  {#snippet toolbar()}<div class="row"><ReloadButton loading={list.loading} onclick={() => void list.fetch({}, [])} /><span class="muted small">{t('tenant.viewHelp')}</span></div>{/snippet}
</DataTable>
