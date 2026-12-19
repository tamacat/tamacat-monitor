<script lang="ts">
  import { formatDateTime, t } from '../lib/boot';
  import { duration, severityLabel, type WithServer } from '../lib/zabbix';
  import FetchBar from '../app/FetchBar.svelte';
  import { MultiList } from '../app/multi.svelte.ts';
  import ServerErrors from '../app/ServerErrors.svelte';
  import ServerMultiSelect from '../app/ServerMultiSelect.svelte';
  import Severity from '../app/Severity.svelte';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import type { Problem } from './dashboard-api.ts';

  type Listed = Problem & { suppressed: boolean };
  type Row = WithServer<Listed>;

  const list = new MultiList<Listed>('/api/zabbix/problems', 500);
  let servers = $state<number[]>([]);
  let text = $state('');
  const search = () => void list.fetch({ q: text }, servers);
  // only open problems, at most the limit
  search();

  const yesNo = (v: boolean) => t(v ? 'common.yes' : 'common.no');
  const columns: Column<Row>[] = [
    { id: 'severity', header: t('field.severity'), text: (p) => severityLabel(p.severity), cell: severity, sort: (p) => p.severity * 1e13 + Date.parse(p.clock), enumerated: true, width: 140 },
    { id: 'name', header: t('field.problem'), text: (p) => p.name, rowHeader: true, width: 320 },
    { id: 'hosts', header: t('field.host'), text: (p) => p.hosts.join(', '), enumerated: true },
    { id: 'server', header: t('field.server'), text: (p) => p.serverName, enumerated: true },
    { id: 'since', header: t('field.since'), text: (p) => formatDateTime(p.clock), sort: (p) => p.clock, width: 170 },
    { id: 'duration', header: t('field.duration'), text: (p) => duration(p.clock), filter: false, sort: (p) => -Date.parse(p.clock), width: 110 },
    { id: 'ack', header: t('field.acknowledged'), text: (p) => yesNo(p.acknowledged), cell: ack, enumerated: true, width: 130 },
    { id: 'suppressed', header: t('field.suppressed'), text: (p) => yesNo(p.suppressed), enumerated: true, hidden: true },
  ];
</script>

{#snippet severity(p: Row)}<Severity value={p.severity} />{/snippet}
{#snippet ack(p: Row)}{#if p.acknowledged}<Status tone="ok">{t('common.yes')}</Status>{:else}{t('common.no')}{/if}{/snippet}

<Shell active="/problems" title={t('nav.problems')} path={[{ text: t('nav.problems'), href: '/problems' }]}>
  {#snippet description()}{t('problem.pageHelp')}{/snippet}
  <ServerErrors failed={list.failed} truncated={list.truncated} limit={list.limit} />
  <DataTable tableId="problems" rows={list.rows} {columns} loading={list.loading} key={(p) => `${p.serverId}:${p.eventId}`}
    empty={t('problem.empty')} defaultSort={{ column: 'severity', descending: true }}>
    {#snippet toolbar()}
      <FetchBar loading={list.loading} onfetch={search}>
        <ServerMultiSelect selected={servers} onchange={(v) => (servers = v)} />
        <input type="search" bind:value={text} placeholder={t('problem.searchPlaceholder')} aria-label={t('problem.searchPlaceholder')} />
      </FetchBar>
    {/snippet}
  </DataTable>
</Shell>
