<script lang="ts">
  import { api } from '../lib/api';
  import { boot, t } from '../lib/boot';
  import { isNumeric, MAX_ITEMS, withItems, type ItemRef } from '../lib/values';
  import { itemHref } from '../lib/zabbix';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import DateRange from '@tamacat/svelte-ui/DateRange.svelte';
  import { DAY, toInstants, type Period, type Unit } from '@tamacat/svelte-ui/range';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import Tabs from '@tamacat/svelte-ui/Tabs.svelte';
  import { itemLabel, MAX_GRAPH_DAYS, MAX_VALUE_DAYS, problemText } from './history-api.ts';
  import HistoryGraph from './HistoryGraph.svelte';
  import HistoryValues from './HistoryValues.svelte';

  const RELATIVE = ([[1, 'hour'], [3, 'hour'], [12, 'hour'], [1, 'day'], [7, 'day'], [30, 'day'], [90, 'day'], [1, 'year']] satisfies [number, Unit][])
    .map(([amount, unit]) => ({ type: 'relative' as const, amount, unit }));

  const params = new URLSearchParams(window.location.search);
  const serverId = Number(params.get('server'));
  const itemIds = [...new Set(params.getAll('item').flatMap((v) => v.split(',')).map(Number).filter((n) => Number.isInteger(n) && n > 0))].slice(0, MAX_ITEMS);

  let items = $state.raw<ItemRef[] | null>(null);
  let error = $state('');
  let view = $state(params.get('view') === 'values' ? 'values' : 'graph');
  let period = $state.raw<Period>(RELATIVE[0]);

  const numeric = $derived(items !== null && items.every((i) => isNumeric(i.valueType)));
  const multiHost = $derived(new Set(items?.map((i) => i.hostId)).size > 1);
  const single = $derived(items?.length === 1 ? items[0] : null);
  const host = $derived(items && !multiHost ? items[0] : null);
  const title = $derived(single ? `${single.hostName}: ${single.name}` : items ? t('history.items', { count: items.length }) : t('common.loading'));

  // item names and types (a minimal history read)
  if (!serverId || itemIds.length === 0) {
    error = t('error.history.items');
  } else {
    const now = Date.now();
    api.get<{ items: ItemRef[] }>(withItems(`/api/zabbix/servers/${serverId}/history`, itemIds, { from: new Date(now - 1000).toISOString(), to: new Date(now).toISOString(), limit: 1 }))
      .then((r) => {
        items = r.items;
        if (!numeric) view = 'values';
        document.title = `${single?.name ?? title} - ${t('nav.history')}`;
      })
      .catch((e) => (error = problemText(e)));
  }

  function setView(v: string) {
    view = v;
    const q = new URLSearchParams(window.location.search);
    q.set('view', v);
    window.history.replaceState(null, '', `?${q}`);
  }

  function validate(p: Period): string | null {
    const [from, to] = toInstants(p);
    const days = (to - from) / DAY;
    return days > 0 && days <= (view === 'values' ? MAX_VALUE_DAYS : MAX_GRAPH_DAYS) ? null : t(view === 'values' ? 'error.period' : 'history.graphPeriod');
  }
</script>

<Shell
  active="/latest"
  {title}
  path={[
    { text: t('nav.latest'), href: `/latest?server=${serverId}` },
    ...(host ? [{ text: host.hostName, href: `/latest?server=${serverId}&host=${host.hostId}` }] : []),
    { text: single?.name ?? t('history.items', { count: itemIds.length }), href: '' },
  ]}>
  {#snippet description()}{#if single}<code>{single.key}</code>{:else}{items?.map((i) => itemLabel(i, multiHost)).join(' / ')}{/if}{/snippet}
  {#snippet actions()}
    {#if single}<a class="button" href={itemHref(serverId, single.itemId)}>{t('nav.items')}</a>{/if}
  {/snippet}
  {#if error}<Alert tone="bad">{error}</Alert>{:else if !items}<Spinner />{/if}
  {#if items}
    <div class="bar">
      <Tabs active={view} onchange={setView} tabs={[
        { id: 'graph', label: t('history.tab.graph'), disabled: !numeric, hint: t('latest.notNumeric') },
        { id: 'values', label: t('history.tab.values') },
      ]} />
      <DateRange value={period} onchange={(p) => (period = p)} relative={RELATIVE} {validate} label={t('history.period')} locale={boot.locale === 'ja' ? 'ja-JP' : 'en-US'} />
    </div>
    {#if view === 'values'}
      <HistoryValues {serverId} {items} {period} {multiHost} />
    {:else if numeric}
      <HistoryGraph {serverId} {itemIds} {period} {multiHost} onperiod={(p) => (period = p)} />
    {/if}
  {/if}
</Shell>

<style>
  .bar {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    justify-content: space-between;
    gap: 8px 16px;
  }
</style>
