<script lang="ts">
  import { boot, formatDateTime, t } from '../lib/boot';
  import { label, severityLabel, type WithServer } from '../lib/zabbix';
  import FetchBar from '../app/FetchBar.svelte';
  import { MultiList } from '../app/multi.svelte.ts';
  import ServerErrors from '../app/ServerErrors.svelte';
  import ServerMultiSelect from '../app/ServerMultiSelect.svelte';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import DateRange from '@tamacat/svelte-ui/DateRange.svelte';
  import { DAY, toInstants, type Period, type Unit } from '@tamacat/svelte-ui/range';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';

  interface Alert {
    alertId: number;
    clock: string;
    actionName: string | null;
    eventName: string | null;
    severity?: number;
    sendTo: string;
    mediaType: string | null;
    userName: string | null;
    status: number;
    retries: number;
    error: string;
    subject: string;
    alertType: number;
  }
  type Row = WithServer<Alert>;

  const MAX_DAYS = 31;
  const last = (amount: number, unit: Unit) => ({ type: 'relative' as const, amount, unit });

  const list = new MultiList<Alert>('/api/zabbix/alerts', 500);
  let servers = $state<number[]>([]);
  let period = $state.raw<Period>(last(1, 'day'));
  let text = $state('');

  function search() {
    const [from, to] = toInstants(period).map((ms) => new Date(ms).toISOString());
    void list.fetch({ from, to, q: text }, servers);
  }
  search();

  function validate(p: Period): string | null {
    const [from, to] = toInstants(p);
    return to > from && to - from <= MAX_DAYS * DAY ? null : t('error.period');
  }

  const columns: Column<Row>[] = [
    { id: 'clock', header: t('field.time'), text: (a) => formatDateTime(a.clock), sort: (a) => a.clock, width: 170 },
    { id: 'server', header: t('field.server'), text: (a) => a.serverName, enumerated: true },
    { id: 'action', header: t('field.action'), text: (a) => a.actionName ?? '-', enumerated: true },
    { id: 'event', header: t('field.event'), text: (a) => (a.eventName ? `${a.severity === undefined ? '' : `[${severityLabel(a.severity)}] `}${a.eventName}` : '-'), rowHeader: true, width: 280 },
    { id: 'type', header: t('field.type'), text: (a) => (a.alertType === 1 ? t('alert.type.1') : a.mediaType ?? t('alert.type.0')), enumerated: true, width: 120 },
    { id: 'sendTo', header: t('field.recipient'), text: (a) => [a.userName, a.sendTo].filter(Boolean).join(' / '), enumerated: true },
    { id: 'status', header: t('field.status'), text: (a) => label('alert.status', a.status), cell: status, enumerated: true, width: 120 },
    { id: 'retries', header: t('field.retries'), text: (a) => String(a.retries), sort: (a) => a.retries, width: 100 },
    { id: 'subject', header: t('field.subject'), text: (a) => a.subject, width: 240 },
    { id: 'error', header: t('dashboard.error'), text: (a) => a.error, hidden: true },
  ];
</script>

{#snippet status(a: Row)}<span title={a.error}><Status tone={a.status === 1 ? 'ok' : a.status === 2 ? 'bad' : 'off'}>{label('alert.status', a.status)}</Status></span>{/snippet}

<Shell active="/alerts" title={t('nav.alerts')} path={[{ text: t('nav.alerts'), href: '/alerts' }]}>
  {#snippet description()}{t('alert.pageHelp')}{/snippet}
  <ServerErrors failed={list.failed} truncated={list.truncated} limit={list.limit} />
  <DataTable tableId="alerts" rows={list.rows} {columns} loading={list.loading} key={(a) => `${a.serverId}:${a.alertId}`}
    empty={t('alert.empty')} defaultSort={{ column: 'clock', descending: true }}>
    {#snippet toolbar()}
      <FetchBar loading={list.loading} onfetch={search}>
        <ServerMultiSelect selected={servers} onchange={(v) => (servers = v)} />
        <DateRange value={period} onchange={(p) => (period = p)} {validate} label={t('alert.period')} locale={boot.locale === 'ja' ? 'ja-JP' : 'en-US'}
          relative={[last(1, 'hour'), last(1, 'day'), last(7, 'day'), last(30, 'day')]} />
        <input class="q" type="search" bind:value={text} placeholder={t('alert.searchPlaceholder')} aria-label={t('alert.searchPlaceholder')} />
      </FetchBar>
    {/snippet}
  </DataTable>
</Shell>

<style>
  .q {
    flex: 0 1 240px;
  }
</style>
