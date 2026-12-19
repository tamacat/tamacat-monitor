<script lang="ts">
  import { untrack } from 'svelte';

  import { api } from '../lib/api';
  import { formatDateTime, t } from '../lib/boot';
  import { formatValue, isNumeric, logSeverityLabel, withItems, type ItemRef } from '../lib/values';
  import FetchBar from '../app/FetchBar.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import { DAY, toInstants, type Period } from '@tamacat/svelte-ui/range';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { downloadCsv, itemLabel, MAX_VALUE_DAYS, problemText, type HistoryRow } from './history-api.ts';

  let { serverId, items, period, multiHost }: { serverId: number; items: ItemRef[]; period: Period; multiHost: boolean } = $props();

  /** Rows per request (the API maximum) and the most rows fetched. */
  const PAGE = 1000;
  const MAX_ROWS = 5000;
  /** numbered: two values of an item can have the same time */
  type Row = HistoryRow & { n: number };

  const byId = $derived(new Map(items.map((i) => [i.itemId, i])));
  const hasNumeric = $derived(items.some((i) => isNumeric(i.valueType)));
  const hasText = $derived(items.some((i) => !isNumeric(i.valueType)));
  const hasLog = $derived(items.some((i) => i.valueType === 2));

  let text = $state('');
  let exclude = $state(false);
  let min = $state('');
  let max = $state('');
  let rows = $state.raw<Row[]>([]);
  let truncated = $state(false);
  let loading = $state(false);
  let error = $state('');
  let seq = 0;

  async function load(p: Period) {
    const n = ++seq;
    const [from, to] = toInstants(p);
    error = '';
    if (to - from > MAX_VALUE_DAYS * DAY) {
      error = t('error.period');
      rows = [];
      loading = false;
      return;
    }
    loading = true;
    try {
      const list: Row[] = [];
      for (let offset = 0; offset < MAX_ROWS; offset += PAGE) {
        const r = await api.get<{ rows: HistoryRow[] }>(withItems(`/api/zabbix/servers/${serverId}/history`, items.map((i) => i.itemId), {
          from: new Date(from).toISOString(), to: new Date(to).toISOString(), q: text, exclude: text ? exclude : null, min, max, limit: PAGE, offset,
        }));
        if (n !== seq) return;
        list.push(...r.rows.map((x, i) => ({ ...x, n: offset + i })));
        if (r.rows.length < PAGE) break;
      }
      rows = list;
      truncated = list.length >= MAX_ROWS;
    } catch (e) {
      if (n !== seq) return;
      error = problemText(e);
      rows = [];
    } finally {
      if (n === seq) loading = false;
    }
  }

  $effect(() => {
    const p = period;
    // the other conditions apply with the button
    untrack(() => void load(p));
  });

  const name = (r: Row) => {
    const i = byId.get(r.itemId);
    return i ? itemLabel(i, multiHost) : String(r.itemId);
  };
  const columns = $derived<Column<Row>[]>([
    { id: 'clock', header: t('field.time'), text: (r) => formatDateTime(r.clock), filter: false, sort: (r) => `${r.clock}:${String(r.ns).padStart(9, '0')}`, width: 190 },
    ...(items.length > 1 ? [{ id: 'item', header: t('field.item'), text: name, enumerated: true, width: 260 }] : []),
    ...(hasLog
      ? ([
          { id: 'logTime', header: t('field.logTime'), text: (r) => formatDateTime(r.logTime), filter: false, sort: (r) => r.logTime ?? '', width: 190, hidden: true },
          { id: 'source', header: t('field.source'), text: (r) => r.source ?? '', enumerated: true },
          { id: 'severity', header: t('field.logSeverity'), text: (r) => (r.severity === undefined ? '' : logSeverityLabel(r.severity)), enumerated: true, width: 130 },
          { id: 'eventId', header: t('field.eventId'), text: (r) => String(r.logEventId ?? ''), filter: false, sort: (r) => r.logEventId ?? 0, width: 110, hidden: true },
        ] satisfies Column<Row>[])
      : []),
    {
      id: 'value',
      header: t('field.value'),
      text: (r) => { const i = byId.get(r.itemId); return i ? formatValue(r.value, i.valueType, i.units) : r.value ?? ''; },
      filter: (r) => r.value ?? '',
      sort: (r) => { const i = byId.get(r.itemId); return i && isNumeric(i.valueType) && r.value !== null ? Number(r.value) : r.value ?? ''; },
      width: 480,
      wrap: true,
      rowHeader: true,
    },
  ]);
</script>

{#if error}<Alert tone="bad">{error}</Alert>{/if}
{#if truncated}<Alert>{t('history.limitReached', { limit: MAX_ROWS })}</Alert>{/if}
<DataTable tableId={untrack(() => hasLog) ? 'history-log' : 'history'} {rows} {columns} {loading} key={(r) => String(r.n)} empty={t('history.empty')}
  defaultSort={{ column: 'clock', descending: true }}>
  {#snippet toolbar()}
    <div class="row spread">
      <FetchBar {loading} onfetch={() => void load(period)}>
        {#if hasText}
          <input type="search" bind:value={text} placeholder={t('history.textFilter')} aria-label={t('history.textFilter')} />
          <label class="check"><input type="checkbox" bind:checked={exclude} />{t('history.exclude')}</label>
        {/if}
        {#if hasNumeric}
          <input class="number" inputmode="decimal" bind:value={min} placeholder={t('history.min')} aria-label={t('history.min')} />
          <input class="number" inputmode="decimal" bind:value={max} placeholder={t('history.max')} aria-label={t('history.max')} />
        {/if}
      </FetchBar>
      <button type="button" disabled={rows.length === 0} onclick={() => downloadCsv(rows, byId)}><Icon name="download" />{t('history.download')}</button>
    </div>
    {#if hasNumeric && hasText}<span class="muted small">{t('history.filterHelp')}</span>{/if}
  {/snippet}
</DataTable>

<style>
  .number {
    width: 100px;
  }
</style>
