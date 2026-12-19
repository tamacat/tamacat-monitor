<script lang="ts">
  import { untrack } from 'svelte';

  import { api } from '../lib/api';
  import { boot, t } from '../lib/boot';
  import { formatBucket, formatNumber, withItems } from '../lib/values';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import type { Series } from '@tamacat/svelte-ui/chart';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import LineChart from '@tamacat/svelte-ui/LineChart.svelte';
  import { toInstants, type Period } from '@tamacat/svelte-ui/range';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import { itemLabel, problemText, type GraphSeries } from './history-api.ts';

  let { serverId, itemIds, period, multiHost, onperiod }: {
    serverId: number;
    itemIds: number[];
    period: Period;
    multiHost: boolean;
    onperiod: (p: Period) => void;
  } = $props();

  const SOURCES = ['auto', 'history', 'trends'] as const;
  let source = $state<(typeof SOURCES)[number]>('auto');
  let minMax = $state(false);
  let series = $state.raw<GraphSeries[] | null>(null);
  let domain = $state.raw<[number, number]>(untrack(() => toInstants(period)));
  let error = $state('');
  let loading = $state(false);
  let seq = 0;

  async function load(p: Period, from: typeof source) {
    const n = ++seq;
    const range = toInstants(p);
    loading = true;
    try {
      const r = await api.get<{ series: GraphSeries[] }>(withItems(`/api/zabbix/servers/${serverId}/graph`, itemIds, {
        from: new Date(range[0]).toISOString(), to: new Date(range[1]).toISOString(), source: from, points: 600,
      }));
      // the period may have been changed in the meantime
      if (n !== seq) return;
      series = r.series;
      domain = range;
      error = '';
    } catch (e) {
      if (n === seq) error = problemText(e);
    } finally {
      if (n === seq) loading = false;
    }
  }

  $effect(() => {
    void load(period, source);
  });

  /** One chart per unit: values of different units have no common axis. */
  const charts = $derived.by(() => {
    const byUnits = new Map<string, Series[]>();
    for (const s of series ?? []) {
      const units = s.item.units;
      const points = s.points.flatMap(([x, min, avg, max]) => (avg === null ? [] : [{ x: x * 1000, y: avg, min: min ?? avg, max: max ?? avg }]));
      byUnits.set(units, [...(byUnits.get(units) ?? []), { name: itemLabel(s.item, multiHost), points, format: (v) => formatNumber(v, units) }]);
    }
    return [...byUnits].map(([units, list]) => ({ units, list }));
  });
  const distinct = (v: string[]) => [...new Set(v)].join(', ');
</script>

<section class="card">
  <div class="row spread">
    <span class="muted small">
      {#if series && series.length > 0}{t('history.sourceInfo', { source: distinct(series.map((s) => t(`history.source.${s.source}`))), bucket: distinct(series.map((s) => formatBucket(s.bucket))) })}{/if}
    </span>
    <div class="row">
      <label class="check"><input type="checkbox" bind:checked={minMax} />{t('history.showMinMax')}</label>
      <select bind:value={source} aria-label={t('history.source')}>{#each SOURCES as s (s)}<option value={s}>{t(`history.source.${s}`)}</option>{/each}</select>
      <button type="button" disabled={loading} onclick={() => void load(period, source)}>{#if loading}<Spinner />{:else}<Icon name="refresh" />{/if}{t('table.fetch')}</button>
    </div>
  </div>
  {#if error}<Alert tone="bad">{error}</Alert>{/if}
  {#each charts as c (c.units)}
    <div>
      {#if charts.length > 1 && c.list.length === 1}<h3>{c.list[0].name}</h3>{/if}
      <LineChart
        series={c.list}
        {domain}
        {loading}
        band={minMax}
        base={c.units === 'B' || c.units === 'Bps' ? 1024 : 1000}
        height={charts.length > 1 ? 220 : 340}
        formatY={(v) => formatNumber(v, c.units, 2)}
        label={c.list.map((s) => s.name).join(', ')}
        empty={t('history.noData')}
        locale={boot.locale === 'ja' ? 'ja-JP' : 'en-US'}
        onselect={(from, to) => onperiod({ type: 'absolute', from: new Date(from).toISOString(), to: new Date(to).toISOString() })} />
    </div>
  {:else}
    {#if loading}<Spinner />{/if}
  {/each}
</section>

<style>
  section {
    display: flex;
    flex-direction: column;
    gap: 14px;
    padding: 12px 16px;
  }
</style>
