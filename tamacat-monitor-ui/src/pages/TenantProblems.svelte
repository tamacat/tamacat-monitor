<script lang="ts">
  import { t } from '../lib/boot';
  import { duration, severityLabel, type WithServer } from '../lib/zabbix';
  import type { MultiList } from '../app/multi.svelte.ts';
  import ReloadButton from '../app/ReloadButton.svelte';
  import ServerErrors from '../app/ServerErrors.svelte';
  import Severity from '../app/Severity.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import type { Problem } from './dashboard-api.ts';

  /** Problems read with the ranges of a tenant. */
  let { list }: { list: MultiList<Problem> } = $props();
  type Row = WithServer<Problem>;

  const columns: Column<Row>[] = [
    { id: 'severity', header: t('field.severity'), text: (p) => severityLabel(p.severity), cell: severity, sort: (p) => p.severity * 1e13 + Date.parse(p.clock), enumerated: true, width: 140 },
    { id: 'name', header: t('field.problem'), text: (p) => p.name, rowHeader: true, width: 320 },
    { id: 'hosts', header: t('field.host'), text: (p) => p.hosts.join(', '), enumerated: true },
    { id: 'server', header: t('field.server'), text: (p) => p.serverName, enumerated: true },
    { id: 'duration', header: t('field.duration'), text: (p) => duration(p.clock), filter: false, sort: (p) => -Date.parse(p.clock), width: 110 },
    { id: 'ack', header: t('field.acknowledged'), text: (p) => t(p.acknowledged ? 'common.yes' : 'common.no'), enumerated: true, width: 130 },
  ];
</script>

{#snippet severity(p: Row)}<Severity value={p.severity} />{/snippet}

<ServerErrors failed={list.failed} truncated={list.truncated} limit={list.limit} />
<DataTable tableId="tenant-problems" rows={list.rows} {columns} loading={list.loading} key={(p) => `${p.serverId}:${p.eventId}`} empty={t('problem.empty')} defaultSort={{ column: 'severity', descending: true }}>
  {#snippet toolbar()}<div class="row"><ReloadButton loading={list.loading} onclick={() => void list.fetch({}, [])} /><span class="muted small">{t('tenant.viewHelp')}</span></div>{/snippet}
</DataTable>
